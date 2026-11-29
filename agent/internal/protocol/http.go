package protocol

import (
	"encoding/json"
	"errors"
	"io"
	"log"
	"net/http"

	"backlogium/agent/internal/pair"
	"backlogium/agent/internal/steam"
)

const Port = 46827

type Identity struct {
	ID      string `json:"id"`
	Name    string `json:"name"`
	Version int    `json:"version"`
}

type Handler struct {
	Identity  Identity
	Pairing   *pair.State
	Installed func() ([]steam.Installed, error)
	Launch    func(uint32) steam.LaunchRefusal
	Log       *log.Logger
}

func (h Handler) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	switch {
	case r.Method == http.MethodPost && r.RequestURI == "/v1/pair":
		h.pair(w, r)
	case r.Method == http.MethodGet && (r.URL.Path == "/v1/hello" || r.URL.Path == "/v1/installed"):
		h.report(w, r)
	case r.Method == http.MethodPost && r.RequestURI == "/v1/launch" && h.Launch != nil:
		h.report(w, r)
	default:
		http.NotFound(w, r)
	}
}

func (h Handler) pair(w http.ResponseWriter, r *http.Request) {
	decoder := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1024))
	decoder.DisallowUnknownFields()
	var input struct {
		PIN string `json:"pin"`
	}
	if decoder.Decode(&input) != nil || decoder.Decode(new(any)) != io.EOF {
		http.Error(w, "invalid pairing request", http.StatusBadRequest)
		return
	}
	secret, err := h.Pairing.Pair(input.PIN)
	switch {
	case errors.Is(err, pair.ErrPINRejected):
		http.Error(w, "pairing code rejected", http.StatusUnauthorized)
	case err != nil:
		h.Log.Print("could not save pairing state")
		http.Error(w, "could not save pairing state", http.StatusServiceUnavailable)
	default:
		h.Log.Print("phone paired")
		writeJSON(w, struct {
			Identity
			Secret string `json:"secret"`
		}{h.Identity, secret})
	}
}

func (h Handler) report(w http.ResponseWriter, r *http.Request) {
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, 1024))
	if err != nil {
		if r.RequestURI == "/v1/launch" {
			writeLaunch(w, http.StatusBadRequest, "refused", "invalid_request")
		} else {
			http.Error(w, "invalid report request", http.StatusBadRequest)
		}
		return
	}
	authorized, err := h.Pairing.Authorize(r.Method, r.RequestURI, body,
		r.Header.Get("X-Backlogium-Timestamp"), r.Header.Get("X-Backlogium-Nonce"), r.Header.Get("X-Backlogium-Signature"))
	if err != nil {
		h.Log.Print("could not record request nonce")
		if r.RequestURI == "/v1/launch" {
			writeLaunch(w, http.StatusServiceUnavailable, "refused", "nonce_persistence_failed")
		} else {
			http.Error(w, "could not record request nonce", http.StatusServiceUnavailable)
		}
		return
	}
	if !authorized {
		http.Error(w, "authentication required", http.StatusUnauthorized)
		return
	}
	switch r.RequestURI {
	case "/v1/hello":
		h.Log.Print("served authenticated hello")
		writeJSON(w, struct {
			Identity
			SupportsLaunch bool `json:"supportsLaunch,omitempty"`
		}{h.Identity, h.Launch != nil})
	case "/v1/launch":
		h.launch(w, body)
	case "/v1/installed":
		games, err := h.Installed()
		if err != nil {
			h.Log.Printf("Steam scan failed: %v", err)
			http.Error(w, "Steam report unavailable", http.StatusServiceUnavailable)
			return
		}
		h.Log.Printf("Steam scan complete: %d installations", len(games))
		writeJSON(w, struct {
			Installed []steam.Installed `json:"installed"`
		}{games})
	default:
		http.NotFound(w, r)
	}
}

func writeJSON(w http.ResponseWriter, value any) {
	writeJSONStatus(w, http.StatusOK, value)
}

func writeJSONStatus(w http.ResponseWriter, code int, value any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(value)
}
