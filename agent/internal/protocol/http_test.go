package protocol

import (
	"bytes"
	"crypto/tls"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"log"
	"net/http"
	"net/http/httptest"
	"strconv"
	"strings"
	"sync"
	"testing"
	"time"

	"backlogium/agent/internal/pair"
	"backlogium/agent/internal/steam"
)

func TestHTTPSPairingAndReports(t *testing.T) {
	dir := t.TempDir()
	cert, id, err := pair.Identity(dir)
	if err != nil {
		t.Fatal(err)
	}
	state := openPairing(t, dir)
	h := Handler{Identity: Identity{id, "Gaming PC", 1}, Pairing: state,
		Installed: func() ([]steam.Installed, error) { return []steam.Installed{}, nil },
		Log:       log.New(io.Discard, "", 0)}
	start := func() *httptest.Server {
		server := httptest.NewUnstartedServer(h)
		server.TLS = &tls.Config{Certificates: []tls.Certificate{cert}}
		server.StartTLS()
		server.Client().Transport.(*http.Transport).TLSClientConfig = &tls.Config{
			InsecureSkipVerify: true, // Authenticate by the pinned leaf, independent of the address.
			VerifyConnection: func(connection tls.ConnectionState) error {
				if !bytes.Equal(connection.PeerCertificates[0].Raw, cert.Certificate[0]) {
					return fmt.Errorf("server certificate changed")
				}
				return nil
			},
		}
		t.Cleanup(server.Close)
		return server
	}
	server := start()
	pin, err := state.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	secret := submitPIN(t, server, pin, http.StatusOK)
	submitPIN(t, server, pin, http.StatusUnauthorized)
	assert := func(method, target, body string, signed bool, timestamp, nonce string, status int) {
		t.Helper()
		req, err := http.NewRequest(method, server.URL+target, strings.NewReader(body))
		if err != nil {
			t.Fatal(err)
		}
		if signed {
			sign(req, secret, "GET", "/v1/installed", "", timestamp, nonce)
		}
		response, err := server.Client().Do(req)
		if err != nil {
			t.Fatal(err)
		}
		defer response.Body.Close()
		if response.StatusCode != status {
			t.Fatalf("%s %s returned %d, want %d", method, target, response.StatusCode, status)
		}
		if status == http.StatusOK {
			body, _ := io.ReadAll(response.Body)
			if strings.TrimSpace(string(body)) != `{"installed":[]}` {
				t.Fatalf("empty report encoded as %s", body)
			}
		}
	}
	const installed = "/v1/installed"
	now := strconv.FormatInt(time.Now().Unix(), 10)
	stale := strconv.FormatInt(time.Now().Add(-3*time.Minute).Unix(), 10)
	nonce := func(n int) string { return fmt.Sprintf("%032x", n) }
	assert("GET", installed, "", false, now, nonce(1), 401)
	assert("GET", installed+"?other=1", "", true, now, nonce(1), 401)
	assert("GET", "/v1/hello", "", true, now, nonce(1), 401)
	assert("GET", installed, "changed", true, now, nonce(1), 401)
	assert("POST", installed, "", true, now, nonce(1), 404)
	assert("GET", "/v1/unknown", "", true, now, nonce(1), 404)
	assert("GET", installed, "", true, stale, nonce(1), 401)
	// Correcting the phone clock restores access with the same paired secret.
	assert("GET", installed, "", true, now, nonce(1), 200)
	assert("GET", installed, "", true, now, nonce(1), 401)

	server.Close()
	if _, actualID, err := pair.Identity(dir); err != nil || actualID != id {
		t.Fatalf("identity changed after restart: %v", err)
	}
	h.Pairing = openPairing(t, dir)
	server = start()
	assert("GET", installed, "", true, now, nonce(1), 401)
	assert("GET", installed, "", true, now, nonce(2), 200)
	pin, err = h.Pairing.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	replacement := submitPIN(t, server, pin, 200)
	server.Close()
	h.Pairing = openPairing(t, dir)
	server = start()
	assert("GET", installed, "", true, now, nonce(3), 401)
	secret = replacement
	assert("GET", installed, "", true, now, nonce(3), 200)
	if err := h.Pairing.Revoke(); err != nil {
		t.Fatal(err)
	}
	server.Close()
	h.Pairing = openPairing(t, dir)
	server = start()
	assert("GET", installed, "", true, now, nonce(4), 401)
}

func TestConcurrentNonceAndScanFailure(t *testing.T) {
	state := openPairing(t, t.TempDir())
	h := Handler{Pairing: state, Installed: func() ([]steam.Installed, error) {
		return nil, fmt.Errorf("secondary library unavailable")
	}, Log: log.New(io.Discard, "", 0)}
	server := httptest.NewTLSServer(h)
	defer server.Close()
	pin, err := state.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	secret := submitPIN(t, server, pin, 200)
	now := strconv.FormatInt(time.Now().Unix(), 10)
	codes := make(chan int, 2)
	var wg sync.WaitGroup
	for range 2 {
		wg.Go(func() {
			req, err := http.NewRequest("GET", server.URL+"/v1/installed", nil)
			if err != nil {
				t.Error(err)
				return
			}
			sign(req, secret, req.Method, req.URL.RequestURI(), "", now, strings.Repeat("0", 32))
			res, err := server.Client().Do(req)
			if err != nil {
				t.Error(err)
				return
			}
			defer res.Body.Close()
			codes <- res.StatusCode
		})
	}
	wg.Wait()
	close(codes)
	got := make(map[int]int)
	for code := range codes {
		got[code]++
	}
	if got[http.StatusServiceUnavailable] != 1 || got[http.StatusUnauthorized] != 1 {
		t.Fatalf("concurrent duplicate responses = %v", got)
	}
}

func openPairing(t *testing.T, dir string) *pair.State {
	t.Helper()
	state, err := pair.Open(dir)
	if err != nil {
		t.Fatal(err)
	}
	return state
}

func submitPIN(t *testing.T, server *httptest.Server, pin string, status int) string {
	t.Helper()
	body := fmt.Sprintf(`{"pin":%q}`, pin)
	res, err := server.Client().Post(server.URL+"/v1/pair", "application/json", strings.NewReader(body))
	if err != nil {
		t.Fatal(err)
	}
	defer res.Body.Close()
	if res.StatusCode != status {
		t.Fatalf("pair response = %d, want %d", res.StatusCode, status)
	}
	if status != 200 {
		return ""
	}
	var paired struct{ Secret string }
	if err := json.NewDecoder(res.Body).Decode(&paired); err != nil || len(paired.Secret) != 64 {
		t.Fatal("pairing did not return a valid secret")
	}
	return paired.Secret
}

func sign(r *http.Request, secret, method, target, body, timestamp, nonce string) {
	key, _ := hex.DecodeString(secret)
	r.Header.Set("X-Backlogium-Timestamp", timestamp)
	r.Header.Set("X-Backlogium-Nonce", nonce)
	r.Header.Set("X-Backlogium-Signature", hex.EncodeToString(pair.Sign(key, method, target, []byte(body), timestamp, nonce)))
}
