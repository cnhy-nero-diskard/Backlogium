package protocol

import (
	"bytes"
	"encoding/json"
	"io"
	"net/http"

	"backlogium/agent/internal/steam"
)

func (h Handler) launch(w http.ResponseWriter, body []byte) {
	appID := launchAppID(body)
	if appID == 0 {
		writeLaunch(w, http.StatusBadRequest, "refused", "invalid_request")
		return
	}
	reason := h.Launch(appID)
	if reason == "" {
		h.Log.Printf("launch appId=%d outcome=accepted", appID)
		writeLaunch(w, http.StatusAccepted, "accepted", "")
		return
	}
	h.Log.Printf("launch appId=%d outcome=refused reason=%s", appID, reason)
	code := http.StatusServiceUnavailable
	if reason == steam.NotInstalled {
		code = http.StatusConflict
	}
	writeLaunch(w, code, "refused", string(reason))
}

func launchAppID(body []byte) uint32 {
	decoder := json.NewDecoder(bytes.NewReader(body))
	if token, err := decoder.Token(); err != nil || token != json.Delim('{') {
		return 0
	}
	if token, err := decoder.Token(); err != nil || token != "appId" {
		return 0
	}
	var appID uint32
	if decoder.Decode(&appID) != nil {
		return 0
	}
	if token, err := decoder.Token(); err != nil || token != json.Delim('}') {
		return 0
	}
	if _, err := decoder.Token(); err != io.EOF {
		return 0
	}
	return appID
}

func writeLaunch(w http.ResponseWriter, code int, status, reason string) {
	writeJSONStatus(w, code, struct {
		Status string `json:"status"`
		Reason string `json:"reason,omitempty"`
	}{status, reason})
}
