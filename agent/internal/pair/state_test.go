package pair

import (
	"encoding/hex"
	"errors"
	"strconv"
	"strings"
	"testing"
	"time"
)

func TestPINExpiresAndLimitsGuesses(t *testing.T) {
	s, err := Open(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	now := time.Now()
	s.now = func() time.Time { return now }
	pin, err := s.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	now = now.Add(PINLifetime)
	if _, err := s.Pair(pin); !errors.Is(err, ErrPINRejected) {
		t.Fatal("accepted expired PIN")
	}
	pin, err = s.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	for range maxAttempts {
		if _, err := s.Pair("bad PIN"); !errors.Is(err, ErrPINRejected) {
			t.Fatal("accepted invalid PIN")
		}
	}
	if _, err := s.Pair(pin); !errors.Is(err, ErrPINRejected) {
		t.Fatal("accepted PIN after guesses exhausted")
	}
}

func TestValidPairingRecoversAfterClockSkew(t *testing.T) {
	s, err := Open(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	now := time.Unix(1_800_000_000, 0)
	s.now = func() time.Time { return now }
	pin, err := s.OpenPIN()
	if err != nil {
		t.Fatal(err)
	}
	secret, err := s.Pair(pin)
	if err != nil {
		t.Fatal(err)
	}
	key, err := hex.DecodeString(secret)
	if err != nil {
		t.Fatal(err)
	}

	staleTimestamp := strconv.FormatInt(now.Add(3*time.Minute).Unix(), 10)
	staleNonce := strings.Repeat("1", 32)
	staleSignature := hex.EncodeToString(Sign(key, "GET", "/v1/installed", nil, staleTimestamp, staleNonce))
	if authorized, err := s.Authorize("GET", "/v1/installed", nil, staleTimestamp, staleNonce, staleSignature); err != nil || authorized {
		t.Fatalf("out-of-window request authorized = %v, %v", authorized, err)
	}

	currentTimestamp := strconv.FormatInt(now.Unix(), 10)
	currentNonce := strings.Repeat("2", 32)
	currentSignature := hex.EncodeToString(Sign(key, "GET", "/v1/installed", nil, currentTimestamp, currentNonce))
	if authorized, err := s.Authorize("GET", "/v1/installed", nil, currentTimestamp, currentNonce, currentSignature); err != nil || !authorized {
		t.Fatalf("request after clock correction authorized = %v, %v", authorized, err)
	}
}
