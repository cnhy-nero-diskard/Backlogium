# Set up Backlogium on your Windows PC

Pair a Windows PC with your Android phone to see which Steam games are ready to play and launch
them from Backlogium. You’ll need
Steam installed on the PC, an Android build of Backlogium with **Desktop companion** in Settings, and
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
2. In Backlogium on Android, open **Settings → Desktop companion**. Tap **Find desktops**
   and select your PC by name.
3. Compare every line of the fingerprint on the phone with the one on the PC. If they match, select
   **The fingerprints match**, enter the code, and tap **Pair desktop**. If they differ, tap **Cancel**.
4. Wait for **Installed games** to show the last check and your games with their icons and disk
   sizes. Tap **Check installed games** to refresh. If the desktop is unreachable, the page
   labels the last available list as a saved report.

Backlogium uses saved library details and checks the public Steam catalog for missing
names or icons.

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
  original date. Use **Check desktop again** on game detail after waking the PC.

## Play on Desktop

Open an installed game and tap **Play on Desktop** under **Game information**. Your PC must be awake
with a launch-capable agent running. If game detail says an update is required, quit the agent,
replace its executable with a current build, and start it again. Your existing pairing carries over.

- **Launch requested** means the PC started Steam’s launch command. Steam may still need to sign
  in, update the game, or show a prompt.
- **Steam reports this game running** means Steam sees the game on your account. The check runs
  for up to two minutes while Backlogium is in the foreground, including when Live Monitor is off.
  The game could have been running already or could be running on another PC.

The launch request travels over your local network. Steam’s account check requires internet access.
If the PC doesn’t answer, Backlogium sends a new request only when you tap **Play on Desktop** again.

## Start with Windows or remove the pairing

Choose **Start with Windows** from the tray menu to open the agent when you sign in. Quit the agent
before moving the executable. Open it from the new folder and turn **Start with Windows** off and on
to update the shortcut.

Use **Settings → Desktop companion → Unpair** in Backlogium to clear the phone’s pairing and saved installation status, even
if the PC is offline. Choose **Revoke pairing** in the PC’s tray to remove the phone’s access there.
The agent supports one paired phone at a time. Pairing a new phone replaces the previous pairing.

## If setup gets stuck

- **If your PC doesn’t appear**, confirm that the tray icon is running and that Windows Firewall
  allows the agent on the Private profile. Try manual address entry. A guest network may block
  connections between devices even when both are connected to it.
- **If the code expires or is rejected**, choose **Pair phone** again on the PC for a fresh code.
  If the PC says **Phone paired** and Android says pairing may have succeeded, revoke it from the
  tray and try with a new code.
- **If the phone can’t authenticate the PC**, check the date and time on both devices and try again.
  If you revoked the pairing, unpair from Android and pair again.
- **If the PC connects but the installation check fails**, make sure all Steam library drives are
  connected and retry. For the cause of a failed scan, open `%LOCALAPPDATA%\BacklogiumAgent\agent.log` on the PC.
