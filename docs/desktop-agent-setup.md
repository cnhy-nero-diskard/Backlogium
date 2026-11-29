# Set up Backlogium on your Windows PC

Pair a Windows PC with your Android phone to see which Steam games are ready to play. You’ll need
Steam installed on the PC, an Android build of Backlogium with **Paired desktop** in Settings, and
both devices on the same trusted home network.

## Build and open the agent

1. Install Go 1.26 or newer. [Go installation guide](https://go.dev/doc/install)
2. Open PowerShell in the root of your copy of Backlogium and run these commands.

   ```powershell
   Set-Location agent
   go build -ldflags '-H=windowsgui' -o backlogium-agent.exe ./cmd/backlogium-agent
   ```

3. Move `backlogium-agent.exe` to a folder where you’ll keep it, then open it from your signed-in
   Windows desktop. Look for the Backlogium Agent icon near the clock, including under **Show hidden icons**.
4. If Windows Firewall prompts, allow the agent on **Private networks**. If you need to add it later,
   use **Windows Security → Firewall & network protection → Allow an app through firewall** and choose
   the executable you built. [Microsoft’s firewall instructions](https://support.microsoft.com/en-us/windows/security/firewall/risks-of-allowing-apps-through-windows-firewall)

If SmartScreen warns about the unsigned executable, verify that you opened the file you built.
You can use **More info → Run anyway** for that build if Windows offers the option.

## Pair your phone

1. On your PC, open the Backlogium Agent tray menu and choose **Pair phone**. Leave the window open.
   It shows the fingerprint and a six-digit pairing code that expires after two minutes.
2. In Backlogium on Android, open **Settings → Account & sync → Paired desktop**. Tap **Find desktops**
   and select your PC by name.
3. Compare every line of the fingerprint on the phone with the one on the PC. If they match, select
   **The fingerprints match**, enter the code, and tap **Pair desktop**. If they differ, tap **Cancel**.
4. Wait for a date to appear under **Installations checked**. You can check again anytime with
   **Check installed games**.

### Enter the address manually

Choose **Show addresses** from the PC tray menu. In **Paired desktop** on Android, tap **Enter address**,
type the address shown on the PC, including the port, and tap **Continue**. Compare the fingerprint
and enter the pairing code as above.

## See what’s ready to play

- Open **Library → Filters → Ready to play** to see tracked games installed on the PC, including
  tracked Family Shared games. The date under the filter tells you when the PC was last checked.
- Open an individual game to see its installation status, size on disk when installed, and the
  date of the check under **Game information**.
- When the PC is asleep or unavailable, Backlogium keeps showing the last successful check and its
  original date. Open **Paired desktop** and use **Check installed games** after waking the PC.

## Start with Windows or remove the pairing

Choose **Start with Windows** from the tray menu to open the agent when you sign in. Quit the agent
before moving the executable. Open it from the new folder and turn **Start with Windows** off and on
to update the shortcut.

Use **Unpair** in Android Settings to clear the phone’s pairing and saved installation status, even
if the PC is offline. Choose **Revoke pairing** in the PC’s tray to remove the phone’s access there.
The agent supports one paired phone at a time. Pairing a new phone replaces the previous pairing.

## If setup gets stuck

- **If your PC doesn’t appear or Android can’t connect**, confirm that the tray icon is running
  and Windows Firewall allows the agent on **Private networks**. Automatic discovery uses mDNS
  over UDP port 5353; pairing and later requests use TCP port 46827. If there was no firewall
  prompt, add the executable under **Allow an app through firewall** and enable it for Private
  networks. Wi-Fi and Ethernet can work together when they share a trusted LAN and multicast is
  allowed between them. A guest network, client isolation, or separate VLAN may block discovery
  or the connection.
- **If entering an address manually**, use the PC’s active Ethernet or Wi-Fi address on the LAN
  reachable from the phone, including `:46827`. If the PC lists several addresses, avoid virtual
  machine, host-only, Wi-Fi Direct, and `169.254.*` addresses. Manual entry bypasses discovery;
  it still requires the phone to reach the PC through the firewall and network.
- **If the code expires or is rejected**, choose **Pair phone** again on the PC for a fresh code.
  If the PC says **Phone paired** and Android says pairing may have succeeded, revoke it from the
  tray and try with a new code.
- **If the phone can’t authenticate the PC**, check the date and time on both devices and try again.
  If you revoked the pairing, unpair from Android and pair again.
- **If the PC connects but the installation check fails**, make sure all Steam library drives are
  connected and retry. For the cause of a failed scan, open `%LOCALAPPDATA%\BacklogiumAgent\agent.log` on the PC.
