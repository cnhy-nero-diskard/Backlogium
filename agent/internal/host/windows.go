//go:build windows

package host

import (
	_ "embed"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"syscall"
	"time"
	"unsafe"

	"backlogium/agent/internal/steam"

	"fyne.io/systray"
	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

//go:embed icon.ico
var icon []byte

type Windows struct{}

func (Windows) StateDir() (string, error) {
	dir, err := windows.KnownFolderPath(windows.FOLDERID_LocalAppData, 0)
	return filepath.Join(dir, "BacklogiumAgent"), err
}

func (Windows) MachineName() (string, error) { return os.Hostname() }

func (w Windows) Launch(appID uint32) steam.LaunchRefusal {
	path, err := w.SteamPath()
	if err != nil {
		return steam.InstallationUnavailable
	}
	return steam.Launch(path, appID)
}

func (Windows) SteamPath() (string, error) {
	for _, registryEntry := range []struct {
		root registry.Key
		key  string
		name string
		view uint32
	}{
		{registry.CURRENT_USER, `Software\Valve\Steam`, "SteamPath", 0},
		{registry.LOCAL_MACHINE, `Software\Valve\Steam`, "InstallPath", registry.WOW64_32KEY},
		{registry.LOCAL_MACHINE, `Software\Valve\Steam`, "InstallPath", registry.WOW64_64KEY},
	} {
		key, err := registry.OpenKey(registryEntry.root, registryEntry.key, registry.QUERY_VALUE|registryEntry.view)
		if err != nil {
			continue
		}
		path, _, err := key.GetStringValue(registryEntry.name)
		key.Close()
		if err == nil && filepath.IsAbs(path) {
			return filepath.Clean(path), nil
		}
	}
	return "", errors.New("Steam installation path not found in the Windows registry")
}

func startupShortcut() (string, error) {
	dir, err := windows.KnownFolderPath(windows.FOLDERID_Startup, 0)
	return filepath.Join(dir, "Backlogium Agent.lnk"), err
}

func (Windows) Autostarts() (bool, error) {
	path, err := startupShortcut()
	if err != nil {
		return false, err
	}
	_, err = os.Stat(path)
	if errors.Is(err, os.ErrNotExist) {
		return false, nil
	}
	return err == nil, err
}

func (Windows) SetAutostart(enabled bool) error {
	path, err := startupShortcut()
	if err != nil {
		return err
	}
	if !enabled {
		err = os.Remove(path)
		if errors.Is(err, os.ErrNotExist) {
			return nil
		}
		return err
	}

	executable, err := os.Executable()
	if err != nil {
		return err
	}
	system, err := windows.GetSystemDirectory()
	if err != nil {
		return err
	}
	const script = `$ErrorActionPreference = 'Stop'
$link = (New-Object -ComObject WScript.Shell).CreateShortcut($env:BACKLOGIUM_SHORTCUT)
$link.TargetPath = $env:BACKLOGIUM_EXECUTABLE
$link.WorkingDirectory = [IO.Path]::GetDirectoryName($env:BACKLOGIUM_EXECUTABLE)
$link.Save()`
	powershell := filepath.Join(system, "WindowsPowerShell", "v1.0", "powershell.exe")
	cmd := exec.Command(powershell, "-NoProfile", "-NonInteractive", "-Command", script)
	cmd.Env = append(os.Environ(), "BACKLOGIUM_SHORTCUT="+path, "BACKLOGIUM_EXECUTABLE="+executable)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: windows.CREATE_NO_WINDOW}
	if output, err := cmd.CombinedOutput(); err != nil {
		return fmt.Errorf("create Startup shortcut: %w (%s)", err, output)
	}
	return nil
}

func (Windows) ShowMessage(title, message string) {
	toUTF16 := func(text string) *uint16 {
		value, _ := windows.UTF16PtrFromString(text)
		return value
	}
	windows.NewLazySystemDLL("user32.dll").NewProc("MessageBoxW").Call(
		0, uintptr(unsafe.Pointer(toUTF16(message))), uintptr(unsafe.Pointer(toUTF16(title))),
		0x00010000, // MB_SETFOREGROUND
	)
}

func (w Windows) RunTray(tray Tray) {
	systray.Run(func() {
		systray.SetIcon(icon)
		systray.SetTooltip("Backlogium Agent")
		status := systray.AddMenuItem("Backlogium Agent", "")
		status.Disable()
		address := systray.AddMenuItem("Show addresses", "Show addresses for manual pairing")
		pair := systray.AddMenuItem("Pair phone", "Open a single-use pairing window")
		revoke := systray.AddMenuItem("Revoke pairing", "Remove the paired phone's access")
		systray.AddSeparator()
		autostart := systray.AddMenuItemCheckbox("Start with Windows", "Start at sign-in", false)
		quit := systray.AddMenuItem("Quit", "Stop reporting and close the agent")
		updateStatus := func() {
			title := "Listening · Ready to pair"
			if tray.Paired() {
				title = "Listening · Phone paired"
			}
			status.SetTitle(title)
			systray.SetTooltip("Backlogium Agent · " + title)
		}

		go func() {
			<-tray.Stopped
			systray.Quit()
		}()
		go func() {
			ticker := time.NewTicker(2 * time.Second)
			defer ticker.Stop()
			updateStatus()
			if enabled, _ := w.Autostarts(); enabled {
				autostart.Check()
			}
			for {
				select {
				case <-ticker.C:
					updateStatus()
				case <-address.ClickedCh:
					w.ShowMessage("Backlogium Agent", tray.Address())
				case <-pair.ClickedCh:
					message, err := tray.Pair()
					if err != nil {
						message = "Could not open pairing: " + err.Error()
					}
					w.ShowMessage("Backlogium · Pair phone", message)
					updateStatus()
				case <-revoke.ClickedCh:
					if err := tray.Revoke(); err != nil {
						w.ShowMessage("Backlogium · Revocation failed", err.Error())
					}
					updateStatus()
				case <-autostart.ClickedCh:
					if err := w.SetAutostart(!autostart.Checked()); err != nil {
						w.ShowMessage("Backlogium · Startup shortcut", err.Error())
					} else if autostart.Checked() {
						autostart.Uncheck()
					} else {
						autostart.Check()
					}
				case <-quit.ClickedCh:
					systray.Quit()
					return
				case <-tray.Stopped:
					return
				}
			}
		}()
	}, nil)
}
