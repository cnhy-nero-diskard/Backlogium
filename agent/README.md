# Backlogium Desktop Agent

The Windows tray agent reports Steam installations to Backlogium on the local network.
See the [desktop setup guide](../docs/desktop-agent-setup.md) for the full Windows and Android walkthrough.

## Build and first run

1. Build with Go 1.26 or newer. From the repository root, run the following in PowerShell.

   ```powershell
   Set-Location agent
   go build -ldflags '-H=windowsgui' -o backlogium-agent.exe ./cmd/backlogium-agent
   ```

2. Move the executable to a permanent location and open it from your signed-in Windows desktop.
   If Windows Firewall prompts, allow access on **Private networks**. Check the firewall rule
   and the Windows network profile first if the phone cannot find or connect to the agent. The
   tray lists the address to enter manually when multicast discovery is unavailable.
3. If SmartScreen warns about the unsigned executable, use **More info → Run anyway** for the
   binary you built yourself.
4. Open **Pair phone** from the tray and **Paired desktop** in Backlogium Settings. Compare the
   full SHA-256 fingerprints before submitting the PIN. Use **Revoke pairing** in the tray to
   remove the phone's access.
5. Use **Start with Windows** in the tray to add or remove the current user's Startup shortcut.
   The shortcut points to the executable's current location. Recreate it after moving the file.

Startup, Steam scan, and connection diagnostics are written to
`%LOCALAPPDATA%\BacklogiumAgent\agent.log`. Pairing codes, shared secrets, and authentication
headers are excluded. Keep the other files in that directory private, including the agent's
certificate key and pairing state.

SteamOS support is an open decision. Its immutable root filesystem and system updates require
installing persistent files in the user's home directory and using a SteamOS autostart mechanism.
