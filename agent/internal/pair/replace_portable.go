//go:build !windows

package pair

import "os"

func replaceFile(temporary, destination string) error { return os.Rename(temporary, destination) }
