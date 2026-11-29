package steam

import (
	"os/exec"
	"path/filepath"
	"slices"
	"strconv"
)

type LaunchRefusal string

const (
	NotInstalled            LaunchRefusal = "not_installed"
	InstallationUnavailable LaunchRefusal = "installation_unavailable"
	InvocationFailed        LaunchRefusal = "invocation_failed"
)

// Launch returns an empty refusal once the Steam invocation has started.
func Launch(root string, appID uint32) LaunchRefusal {
	return launch(root, appID, func(cmd *exec.Cmd) error {
		if err := cmd.Start(); err != nil {
			return err
		}
		_ = cmd.Process.Release()
		return nil
	})
}

func launch(root string, appID uint32, start func(*exec.Cmd) error) LaunchRefusal {
	games, err := Scan(root)
	if err != nil {
		return InstallationUnavailable
	}
	if !slices.ContainsFunc(games, func(game Installed) bool { return game.AppID == appID }) {
		return NotInstalled
	}
	cmd := exec.Command(filepath.Join(root, "steam.exe"), "-applaunch", strconv.FormatUint(uint64(appID), 10))
	cmd.Dir = root
	if err := start(cmd); err != nil {
		return InvocationFailed
	}
	return ""
}
