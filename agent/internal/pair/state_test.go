package pair

import (
	"errors"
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
