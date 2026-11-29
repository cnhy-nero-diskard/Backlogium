//go:build !windows

package main

import (
	"fmt"
	"os"
)

func run() {
	fmt.Fprintln(os.Stderr, "The Backlogium tray agent runs on Windows.")
	os.Exit(1)
}
