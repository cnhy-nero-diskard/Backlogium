package main

import (
	"context"
	"crypto/tls"
	"errors"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"time"

	"backlogium/agent/internal/discovery"
	"backlogium/agent/internal/host"
	"backlogium/agent/internal/pair"
	"backlogium/agent/internal/protocol"
	"backlogium/agent/internal/steam"
)

func run() {
	desktop := host.Windows{}
	if err := serve(desktop); err != nil {
		desktop.ShowMessage("Backlogium Agent", err.Error())
	}
}

func serve(desktop host.Host) error {
	stateDir, err := desktop.StateDir()
	if err != nil {
		return err
	}
	if err := os.MkdirAll(stateDir, 0700); err != nil {
		return err
	}
	// Acquire the listener before opening persistent state to exclude a second agent.
	listener, err := net.Listen("tcp", ":"+strconv.Itoa(protocol.Port))
	if err != nil {
		return fmt.Errorf("Could not listen on port %d. Check if Backlogium Agent is already running.", protocol.Port)
	}
	defer listener.Close()

	logPath := filepath.Join(stateDir, "agent.log")
	if info, err := os.Stat(logPath); err == nil && info.Size() >= 1<<20 {
		_ = os.Rename(logPath, logPath+".old")
	}
	file, err := os.OpenFile(logPath, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0600)
	if err != nil {
		return err
	}
	defer file.Close()
	logger := log.New(file, "", log.LstdFlags)
	logger.Print("starting Backlogium Agent")
	cert, id, err := pair.Identity(stateDir)
	if err != nil {
		logger.Printf("identity initialization failed: %v", err)
		return err
	}
	state, err := pair.Open(stateDir)
	if err != nil {
		logger.Printf("pairing state could not be opened: %v", err)
		return err
	}
	name, err := desktop.MachineName()
	if err != nil {
		name = "Windows desktop"
	}
	scan := func() ([]steam.Installed, error) {
		path, err := desktop.SteamPath()
		if err != nil {
			return nil, err
		}
		return steam.Scan(path)
	}
	server := &http.Server{
		Handler: protocol.Handler{
			Identity: protocol.Identity{ID: id, Name: name, Version: 1},
			Pairing:  state, Installed: scan, Launch: desktop.Launch, Log: logger,
		},
		ErrorLog:          log.New(io.Discard, "", 0),
		ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout:       8 * time.Second,
		WriteTimeout:      20 * time.Second,
		IdleTimeout:       20 * time.Second,
		MaxHeaderBytes:    8 << 10,
	}
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	stopped := make(chan struct{})
	go func() {
		defer close(stopped)
		tlsListener := tls.NewListener(listener, &tls.Config{
			Certificates: []tls.Certificate{cert}, MinVersion: tls.VersionTLS12,
		})
		logger.Printf("listening on TCP port %d", protocol.Port)
		if err := server.Serve(tlsListener); !errors.Is(err, http.ErrServerClosed) {
			logger.Printf("HTTPS listener stopped: %v", err)
		}
	}()
	advertised := make(chan struct{})
	go func() {
		defer close(advertised)
		discovery.Advertise(ctx, id, name, protocol.Port, logger)
	}()
	go func() {
		if games, err := scan(); err != nil {
			logger.Printf("startup Steam scan failed: %v", err)
		} else {
			logger.Printf("startup Steam scan complete: %d installations", len(games))
		}
	}()
	desktop.RunTray(host.Tray{
		Address: func() string {
			addresses := discovery.ManualAddresses(protocol.Port)
			if len(addresses) == 0 {
				return "No network addresses are currently available."
			}
			return strings.Join(addresses, "\n")
		},
		Paired: state.Paired,
		Pair: func() (string, error) {
			pin, err := state.OpenPIN()
			if err != nil {
				return "", err
			}
			logger.Print("local pairing window opened")
			fingerprint := strings.Join([]string{id[:16], id[16:32], id[32:48], id[48:]}, "\n")
			return fmt.Sprintf(
				"Compare this fingerprint in Backlogium Settings before entering the pairing code.\n\n%s\n\nPairing code %s\nExpires in two minutes.",
				fingerprint, pin,
			), nil
		},
		Revoke: func() error {
			err := state.Revoke()
			if err == nil {
				logger.Print("phone pairing revoked locally")
			}
			return err
		},
		Stopped: stopped,
	})
	cancel()
	_ = server.Close()
	<-stopped
	<-advertised
	logger.Print("agent stopped")
	return nil
}
