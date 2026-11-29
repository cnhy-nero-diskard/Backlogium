package pair

import (
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"math/big"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	PINLifetime = 2 * time.Minute
	maxAttempts = 5
	window      = 120 // seconds on either side of receipt
	maxNonces   = 4096
)

var ErrPINRejected = errors.New("pairing code rejected")

type storedState struct {
	Secret string           `json:"secret"`
	Nonces map[string]int64 `json:"nonces,omitempty"`
}

type State struct {
	mu          sync.Mutex
	path        string
	now         func() time.Time
	saved       storedState
	pin         string
	pinDeadline time.Time
	attempts    int
}

func Open(dir string) (*State, error) {
	s := &State{path: filepath.Join(dir, "pairing.json"), now: time.Now}
	bytes, err := os.ReadFile(s.path)
	if errors.Is(err, os.ErrNotExist) {
		return s, nil
	}
	if err != nil {
		return nil, err
	}
	if err := json.Unmarshal(bytes, &s.saved); err != nil {
		return nil, errors.New("invalid persisted pairing state")
	}
	if s.saved.Secret != "" && !validHex(s.saved.Secret, 32) {
		return nil, errors.New("invalid persisted pairing secret")
	}
	return s, nil
}

func (s *State) OpenPIN() (string, error) {
	code, err := rand.Int(rand.Reader, big.NewInt(1_000_000))
	if err != nil {
		return "", err
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.pin = fmt.Sprintf("%06d", code.Int64())
	s.pinDeadline = s.now().Add(PINLifetime)
	s.attempts = 0
	return s.pin, nil
}

func (s *State) Pair(pin string) (string, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.pin == "" || !s.now().Before(s.pinDeadline) || s.attempts >= maxAttempts {
		return "", ErrPINRejected
	}
	s.attempts++
	if subtle.ConstantTimeCompare([]byte(pin), []byte(s.pin)) != 1 {
		return "", ErrPINRejected
	}
	secret := make([]byte, 32)
	if _, err := rand.Read(secret); err != nil {
		return "", err
	}
	next := storedState{Secret: hex.EncodeToString(secret)}
	if err := s.persist(next); err != nil {
		return "", err
	}
	s.pin = ""
	return next.Secret, nil
}

func (s *State) Paired() bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.saved.Secret != ""
}

func (s *State) Revoke() error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.pin = ""
	return s.persist(storedState{})
}

func (s *State) persist(next storedState) error {
	bytes, err := json.Marshal(next)
	if err == nil {
		err = writePrivate(s.path, bytes)
	}
	if err == nil {
		s.saved = next
	}
	return err
}

// Sign uses one line per value. Hashing the body avoids ambiguity from arbitrary body data.
func Sign(key []byte, method, target string, body []byte, timestamp, nonce string) []byte {
	bodyHash := sha256.Sum256(body)
	mac := hmac.New(sha256.New, key)
	fmt.Fprintf(mac, "%s\n%s\n%x\n%s\n%s", method, target, bodyHash, timestamp, nonce)
	return mac.Sum(nil)
}

func (s *State) Authorize(method, target string, body []byte, timestamp, nonce, signature string) (bool, error) {
	t, err := strconv.ParseInt(timestamp, 10, 64)
	if err != nil || strconv.FormatInt(t, 10) != timestamp || !validHex(nonce, 16) || !validHex(signature, 32) {
		return false, nil
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	now := s.now().Unix()
	if s.saved.Secret == "" || t < now-window || t > now+window {
		return false, nil
	}
	key, _ := hex.DecodeString(s.saved.Secret)
	proof, _ := hex.DecodeString(signature)
	if !hmac.Equal(proof, Sign(key, method, target, body, timestamp, nonce)) {
		return false, nil
	}
	if expires, ok := s.saved.Nonces[nonce]; ok && expires >= now {
		return false, nil
	}
	next := storedState{Secret: s.saved.Secret, Nonces: make(map[string]int64, len(s.saved.Nonces)+1)}
	for seen, expires := range s.saved.Nonces {
		if expires >= now {
			next.Nonces[seen] = expires
		}
	}
	if len(next.Nonces) >= maxNonces {
		return false, nil
	}
	next.Nonces[nonce] = t + window
	if err := s.persist(next); err != nil {
		return false, err
	}
	return true, nil
}

func validHex(value string, bytes int) bool {
	if len(value) != 2*bytes || value != strings.ToLower(value) {
		return false
	}
	_, err := hex.DecodeString(value)
	return err == nil
}
