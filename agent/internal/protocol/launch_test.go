package protocol

import (
	"bytes"
	"fmt"
	"io"
	"log"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"testing"
	"time"

	"backlogium/agent/internal/steam"
)

func TestLaunchAuthenticatesExactRequestAndRecordsDecision(t *testing.T) {
	state := openPairing(t, t.TempDir())
	pin, err := state.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	var logs bytes.Buffer
	var calls []uint32
	handler := Handler{
		Identity: Identity{"desktop", "Gaming PC", 1},
		Pairing:  state,
		Log:      log.New(&logs, "", 0),
		Installed: func() ([]steam.Installed, error) {
			return []steam.Installed{{AppID: 42}}, nil
		},
		Launch: func(appID uint32) steam.LaunchRefusal {
			calls = append(calls, appID)
			if appID != 42 {
				return steam.NotInstalled
			}
			return ""
		},
	}
	server := httptest.NewServer(handler)
	defer server.Close()
	secret := submitPIN(t, server, pin, http.StatusOK)
	stamp := strconv.FormatInt(time.Now().Unix(), 10)
	send := func(method, path, body, signedBody, timestamp string, nonce, code int, response string) {
		t.Helper()
		req := httptest.NewRequest(method, path, strings.NewReader(body))
		if timestamp != "" {
			sign(req, secret, method, path, signedBody, timestamp, fmt.Sprintf("%032x", nonce))
		}
		res := httptest.NewRecorder()
		handler.ServeHTTP(res, req)
		if res.Code != code || (response != "" && strings.TrimSpace(res.Body.String()) != response) {
			t.Fatalf("%s %s = %d %s, want %d %s", method, path, res.Code, res.Body, code, response)
		}
	}
	const path = "/v1/launch"
	const body = `{"appId":42}`
	send("GET", "/v1/hello", "", "", stamp, 1, 200, `{"id":"desktop","name":"Gaming PC","version":1,"supportsLaunch":true}`)
	send("GET", "/v1/installed", "", "", stamp, 2, 200, `{"installed":[{"appId":42,"sizeBytes":0}]}`)
	send("POST", path, body, body, "", 3, 401, "")
	send("POST", path, body, `{"appId":43}`, stamp, 3, 401, "")
	send("POST", path, body, body, strconv.FormatInt(time.Now().Add(-3*time.Minute).Unix(), 10), 3, 401, "")
	send("POST", path+"?x=1", body, body, stamp, 3, 404, "")
	send("POST", "/v1/%6caunch", body, body, stamp, 3, 404, "")
	send("POST", "/v1/stop", body, body, stamp, 3, 404, "")
	send("GET", path, body, body, stamp, 3, 404, "")
	for i, invalid := range []string{
		`{}`, `[]`, `{"AppId":42}`, `{"appId":null}`, `{"appId":0}`, `{"appId":-1}`,
		`{"appId":4294967296}`, `{"appId":"42"}`, `{"appId":4.2e1}`, `{"appId":42,"appId":42}`,
		`{"appId":42,"args":[]}`, body + " {}", body + strings.Repeat(" ", 1024),
	} {
		send("POST", path, invalid, invalid, stamp, 10+i, 400, `{"status":"refused","reason":"invalid_request"}`)
	}
	if len(calls) != 0 {
		t.Fatalf("invoked Steam for invalid or read-only requests: %v", calls)
	}
	send("POST", path, body, body, stamp, 30, 202, `{"status":"accepted"}`)
	send("POST", path, body, body, stamp, 30, 401, "")
	const absent = `{"appId":4294967295}`
	send("POST", path, absent, absent, stamp, 31, 409, `{"status":"refused","reason":"not_installed"}`)
	if len(calls) != 2 || calls[0] != 42 || calls[1] != 4294967295 {
		t.Fatalf("launch calls = %v", calls)
	}
	for _, entry := range []string{"appId=42 outcome=accepted", "appId=4294967295 outcome=refused reason=not_installed"} {
		if !strings.Contains(logs.String(), entry) {
			t.Errorf("missing log entry %q", entry)
		}
	}
}

func TestLaunchRefusesWhenNonceCannotBePersisted(t *testing.T) {
	root := t.TempDir()
	dir := filepath.Join(root, "state")
	if err := os.Mkdir(dir, 0o700); err != nil {
		t.Fatal(err)
	}
	state := openPairing(t, dir)
	pin, err := state.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	secret, err := state.Pair(pin)
	if err != nil {
		t.Fatal(err)
	}

	if err := os.Rename(dir, filepath.Join(root, "moved-state")); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(dir, []byte("not a directory"), 0o600); err != nil {
		t.Fatal(err)
	}

	var launchCalls int
	handler := Handler{
		Pairing: state,
		Log:     log.New(io.Discard, "", 0),
		Launch: func(uint32) steam.LaunchRefusal {
			launchCalls++
			return ""
		},
	}
	const path = "/v1/launch"
	const body = `{"appId":42}`
	req := httptest.NewRequest(http.MethodPost, path, strings.NewReader(body))
	sign(req, secret, http.MethodPost, path, body, strconv.FormatInt(time.Now().Unix(), 10), fmt.Sprintf("%032x", 1))
	response := httptest.NewRecorder()
	handler.ServeHTTP(response, req)

	if response.Code != http.StatusServiceUnavailable {
		t.Fatalf("launch response = %d %s, want 503", response.Code, response.Body)
	}
	if got := response.Header().Get("Content-Type"); got != "application/json" {
		t.Fatalf("launch response content type = %q, want application/json", got)
	}
	if got, want := strings.TrimSpace(response.Body.String()), `{"status":"refused","reason":"nonce_persistence_failed"}`; got != want {
		t.Fatalf("launch response body = %s, want %s", got, want)
	}
	if launchCalls != 0 {
		t.Fatalf("launch invoked %d times after nonce persistence failed", launchCalls)
	}
}
