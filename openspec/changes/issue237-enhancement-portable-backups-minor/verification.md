# Portable backup verification

Two disposable Android 17 (API 37) emulators ran with host GPU rendering verified by the repository launcher. The device build used a local Steam API fixture and a test identity. The fixture provided 10 games and 31 imported history sessions.

## Scheduled writes

The source selected a folder under Documents with the Android directory picker. The existing WorkManager periodic job saved a readable JSON backup in each case.

| Condition | Result |
| --- | --- |
| Backlogium in the background | The due periodic run completed and saved the first file. |
| App process terminated | The next periodic run started a new process and saved a second file with no activity in the foreground. |
| Device rebooted | The periodic job resumed after device unlock and saved a third file before Backlogium was reopened. |

The test advanced the disposable guest clock to make each interval due and requested the registered JobScheduler job when needed. Each export contained all 10 games and 31 sessions, excluded the fixture API key, and preserved the prior files byte for byte.

## Temporary share access

After the disclosure, the Sharesheet delivered the saved file to a test receiving app with a separate UID. The receiver opened the content URI after 2.5 seconds and read exactly the original bytes. Android denied write access and read access to a different URI. Host tests also checked that the provider excludes other cache paths and that cache cleanup preserves an already-open read.
