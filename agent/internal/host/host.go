package host

type Host interface {
	StateDir() (string, error)
	SteamPath() (string, error)
	MachineName() (string, error)
	Autostarts() (bool, error)
	SetAutostart(bool) error
	RunTray(Tray)
	ShowMessage(title, message string)
}

type Tray struct {
	Address func() string
	Paired  func() bool
	Pair    func() (string, error)
	Revoke  func() error
	Stopped <-chan struct{}
}
