package steam

import (
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"strings"
	"testing"
)

func TestLaunchChecksCurrentCompleteScan(t *testing.T) {
	root := t.TempDir()
	writeFixture(t, root, "libraryfolders.vdf", fmt.Sprintf(`"libraryfolders" { "0" %q }`, root))
	writeFixture(t, root, "appmanifest_42.acf", installedGame)
	var calls int
	var startError error
	start := func(cmd *exec.Cmd) error {
		calls++
		expected := filepath.Join(root, "steam.exe")
		if cmd.Path != expected || cmd.Dir != root || !slices.Equal(cmd.Args, []string{expected, "-applaunch", "42"}) {
			t.Fatalf("unexpected Steam command: %v (dir %s)", cmd.Args, cmd.Dir)
		}
		return startError
	}
	check := func(appID uint32, want LaunchRefusal, wantCalls int) {
		t.Helper()
		if got := launch(root, appID, start); got != want || calls != wantCalls {
			t.Fatalf("launch = %q, calls = %d, want %q and %d", got, calls, want, wantCalls)
		}
	}
	check(42, "", 1)
	startError = errors.New("could not start")
	check(42, InvocationFailed, 2)
	check(0xFFFFFFFF, NotInstalled, 2)
	writeFixture(t, root, "appmanifest_42.acf", strings.Replace(installedGame, `"StateFlags" "4"`, `"StateFlags" "2"`, 1))
	check(42, NotInstalled, 2)
	if err := os.Remove(filepath.Join(root, "steamapps", "appmanifest_42.acf")); err != nil {
		t.Fatal(err)
	}
	check(42, NotInstalled, 2)
	writeFixture(t, root, "appmanifest_42.acf", installedGame)
	writeFixture(t, root, "libraryfolders.vdf", fmt.Sprintf(`"libraryfolders" { "0" %q "1" %q }`, root, filepath.Join(root, "offline")))
	check(42, InstallationUnavailable, 2)
}
