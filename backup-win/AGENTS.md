# backup-win

Windows desktop backup utility ("SI Backup"). Java + Swing with the FlatLaf dark theme. It lives in the system tray and is meant to back up chosen directories to a cloud provider, either periodically or by watching them for changes.

This directory is one part of a monorepo (see `../AGENTS.md`; the cloud infrastructure lives in `../aws`, `../cf` and `../gc`).

## Keeping this file up to date

If your changes make anything here inaccurate or leave out something a future agent needs, update this file as part of the same task. Typical triggers:

- a feature is implemented, removed or stubbed (see **Current state**)
- classes or packages are added, renamed, moved or given a different responsibility
- build, run, test or version steps change, or dependencies are added or removed
- a convention or constraint changes (threading, ports, file locations, persisted formats)

Describe what the code does now, not what is planned, unless it is marked as planned. Changes that do not affect anything described here need no update.

## Build and run

Run these from `backup-win/`.

| Task  | Command           |
| ----- | ----------------- |
| Run   | `./gradlew run`   |
| Build | `./gradlew build` |
| Test  | `./gradlew test`  |

The shared library `../backup-core` (see its `AGENTS.md`) is included as the subproject `:backup-core`, so these also build and test it.

- Gradle 9.8.0 (wrapper). The IDE project uses JDK 27; `build.gradle` does not pin a toolchain.
- `Main` uses an instance-less `static void main()` (no arguments, not public), so it needs a JDK that supports this.
- The JVM flag `--enable-native-access=ALL-UNNAMED` is needed for FlatLaf. It is set in `build.gradle` and in the VS Code launch configuration (`../.vscode/launch.json`); keep both in step.
- Dependencies: the `:backup-core` subproject, FlatLaf 3.6, Gson 2.15.0, JNA Platform 5.19.1 (DPAPI); JUnit 6 for tests.
- Run tests with Gradle, not from the IDE: `build.gradle` points `LOCALAPPDATA` to a temporary directory, so that they do not touch the user's settings. Tests that write settings must check this first, as `EncryptionSettingsTest` does.

## Versioning

The version is owned by the root `../package.json`. Do not edit it by hand in this directory. Change it there, then run `npm run sync-version` from the repo root, which rewrites:

- the unindented `version = '...'` line in `build.gradle`
- `APP_VERSION` in `Constants.java`

The window title shows `APP_VERSION`.

## Layout

All sources are under `src/main/java/com/ttetrafon/`.

| Path                                         | Responsibility                                                                                                                                                                                                                                                   |
| -------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `Main.java`                                  | Entry point: loads settings, enforces single instance, sets the look and feel, creates the window and tray icon                                                                                                                                                  |
| `Constants.java`                             | App version and file names (`CONFIG_FILE`)                                                                                                                                                                                                                       |
| `window/MainWindow.java`                     | Main frame with the tabs; hides to tray on close or minimise; shows the warning when settings cannot be saved, above the status bar                                                                                                                              |
| `window/MainPanel.java` | "Main" tab; holds the "Encryption" section |
| `window/EncryptionPanel.java` | "Encryption" section of that tab: sets up, unlocks or changes the encryption, depending on its state; shows a new recovery key once |
| `window/NewPassphrasePanel.java` | Fields of that section to generate or type a passphrase, with its strength. It must be repeated unless it is visible |
| `window/StatusBar.java`                      | Bottom line on every tab: the latest log message (shortened to fit, full text in the tooltip, click opens "Logs") and the connection status                                                                                                                      |
| `window/SetsPanel.java`                      | Base of the two tabs below: a scrollable list of saved sets with an "Add Set" button                                                                                                                                                                             |
| `window/PeriodicBackupPanel.java`            | "Periodic Backup" tab; lists `PeriodicBackupSet`s                                                                                                                                                                                                                |
| `window/LiveWatchPanel.java`                 | "Live Watch" tab; lists plain `BackupSet`s                                                                                                                                                                                                                       |
| `window/LogsPanel.java`                      | "Logs" tab; the latest log messages, following new ones unless scrolled up, and a "Settings" section below them with the `LogSetting`s, applied and saved on every change                                                                                        |
| `window/HelpPanel.java`                      | "Help" tab; shows the instructions in `src/main/resources/help.html`                                                                                                                                                                                             |
| `window/BackupSet.java`                      | One named set: `[id] name` with "Rename" (inline field with "OK" / "Cancel"; 1 to 50 characters, duplicates allowed), its "Set Options", "Directories" and "Filter" sections (the filter takes a third of the width, right of the directories), and "Remove set" |
| `window/PeriodicBackupSet.java`              | A `BackupSet` with a "Timing" section below the options                                                                                                                                                                                                          |
| `window/SetOptionsPanel.java`                | "Set Options" section of every set: "Active" checkbox and "Sync type" selector; reports each change to its set                                                                                                                                                   |
| `window/DirectoriesPanel.java`               | "Directories" section of that tab; owns the directory list model                                                                                                                                                                                                 |
| `window/TimingPanel.java`                    | "Timing" section of a periodic set: absolute, repeated and relative timing controls and their list; reports changes to its set                                                                                                                                   |
| `window/FilterPanel.java`                    | "Filter" section: text area for rclone-style filter rules, one per line; saved only by "Update", and "Revert" restores the saved text (both enabled only while the text differs from it)                                                                         |
| `window/AddDirectoryPanel.java`              | Path field, "Browse..." and "Add Selected"; validates the directory                                                                                                                                                                                              |
| `window/DirectoryListPanel.java`             | Multi-select directory list; removal by button or Delete key                                                                                                                                                                                                     |
| `window/Singleton.java`                      | Single instance lock on loopback port 47553; a second launch asks the first to show its window                                                                                                                                                                   |
| `watcher/WatchedDirectoriesModel.java`       | Sorted (case-insensitive), duplicate-free `ListModel<Path>`                                                                                                                                                                                                      |
| `backup/BackupSets.java`                     | Reads and writes the sets in the settings: names, options, timings, directories and filters. One instance per kind: `PERIODIC` and `LIVE_WATCH` (no timings)                                                                                                     |
| `backup/EncryptionSettings.java` | The encryption of this computer in the settings: its state, the unlocked `Encryption`, and changes to them (`prepare...` on any thread, then `save` on the event dispatch thread). Use `INSTANCE` |
| `backup/SyncType.java`                       | Two-way, upload or download, with the text shown and saved for each                                                                                                                                                                                              |
| `backup/Timings.java`                        | Absolute, repeated and relative timings of a set                                                                                                                                                                                                                 |
| `backup/Orchestrator.java`                   | Creates a `Backuper` and a `Watcher` from two directory models                                                                                                                                                                                                   |
| `backup/Backuper.java`                       | Periodic backup of changed files (stub)                                                                                                                                                                                                                          |
| `backup/Watcher.java`                        | Real-time backup on file changes (stub)                                                                                                                                                                                                                          |
| `backup/Helper.java`                         | Empty                                                                                                                                                                                                                                                            |
| `cloud/CloudProvider.java`, `cloud/Aws.java` | Provider interface and AWS implementation (both empty)                                                                                                                                                                                                           |
| `util/FileHandler.java`                      | All file and directory access: path parsing, directory checks and creation, local app data location, UTF-8 read and write; reports failure by return value (`null` / `false`) instead of throwing                                                                |
| `util/Logger.java`                           | `info` / `warn` / `error` to the console, the log file, the "Logs" tab and the status bar (see **Logs**)                                                                                                                                                         |
| `util/LogSetting.java`                       | The limits of the logger (files, file size, messages in the window) with their defaults; reads and saves them in the settings                                                                                                                                    |
| `util/Dpapi.java` | Protects data with the Windows account of the user |
| `util/LocalSettings.java`                    | Settings singleton; creates the settings directory, reads the settings file at startup and writes it on every change                                                                                                                                             |

The tray icon image is `src/main/resources/icon.png`. The text of the "Help" tab is `src/main/resources/help.html` (encryption, sets, options, timings, directories, filters), limited to the HTML 3.2 and CSS that Swing supports. Update it when the behaviour or labels it describes change, and remove its note that backups do not run once they do.

## Current state

Working:

- Tray icon with "Open", "Backup Now" and "Exit"; clicking the icon opens the window
- Single instance behaviour
- Loading and saving local settings (see **Local settings**)
- Adding, renaming and removing (after confirmation) sets on the "Periodic Backup" and "Live Watch" tabs; they are saved and restored
- Setting whether a set is active and its sync type; saved and restored. Nothing acts on them yet
- Adding and removing the directories of a set; saved and restored
- Setting up the encryption, changing the passphrase, replacing the recovery key, and unlocking with either when Windows cannot read the key
- Timings of a periodic set: adding single date-times (must be in the future), adding repeated timings (every N days/weeks/months/years, on a day, at a time), setting the single interval, no duplicates, removing by button or Delete key; saved and restored. Nothing runs from them yet

Not implemented:

- The "Cloud Providers" tab is an empty panel, and "Main" has only the encryption
- The encryption is not used for any files yet. `repo.json` is not uploaded, so other computers cannot join; setting up a second one makes a different key
- Nothing watches the directories of the live watch sets
- "Backup Now" has no action listener
- The connection status in the status bar is a placeholder that always says "Not configured"
- No scheduling from the saved timings; absolute timings are not removed after they pass
- The filter text is saved and restored but not used or validated. It is meant to follow rclone's `--filter-from` rules: `+ pattern` includes, `- pattern` excludes, `#` is a comment, the first match wins, unmatched files are included
- No backup, file watching or upload logic; `Orchestrator` is never instantiated. The planned design is in [../docs/storage-protocol.md](../docs/storage-protocol.md)

Known issue:

- "Exit" has two action listeners in `Main.java`. The first calls `System.exit(0)`, so the second (which releases the single instance lock and removes the tray icon) never runs.

## Local settings

- Directory: `%LOCALAPPDATA%\system-intelligence\Backup\` (falls back to `{user.home}\AppData\Local` if the variable is unset). Created at startup if missing.
- File: `config.json` (`Constants.CONFIG_FILE`), UTF-8, strict JSON with an object at the top level. Read and written with Gson. Keys that the app does not use are preserved.
- The file is optional; it is first written when a setting changes.
- Keys:
  - `periodic-backup-sets` (`Constants.PERIODIC_BACKUP_SETS_KEY`): object of sets keyed by numeric identifier, shown in numeric order, for example `{"1": {"name": "Set 1"}}`. A new set gets the highest identifier in use plus one, so the identifier of a removed last set is reused. A full entry is `{"name": "Photos", "active": true, "sync-type": "two-way", "timings": {"absolute": [{"at": "2026-12-31T18:00"}], "repeated": [{"every": 2, "unit": "weeks", "day": "monday", "time": "18:00", "from": "2026-12-30"}], "relative": {"every": 2, "unit": "hours"}}, "directories": ["C:\\Photos"], "filter": ["- **/build/**", "# Catch everything else", "+ **"]}`; `active` is true and `sync-type` (`two-way`/`upload`/`download`) is `two-way` when absent or invalid, and each is written only once changed; `filter` holds the lines of text as written, blank ones included, and a set without it uses the default (the last two lines of the example); `at` and `time` are local; for `repeated`, `unit` is `days`/`weeks`/`months`/`years`, `day` is absent for days, a weekday name for weeks and 1-31 for months and years, `month` (a month name) is present only for years, and `from` is the date it was added, from which periods are counted; `relative` is absent when no interval is set. Timings or directories that cannot be parsed are skipped, and dropped when that list is next saved.
  - `live-watch-sets` (`Constants.LIVE_WATCH_SETS_KEY`): the same, without `timings`. Its identifiers are independent of the periodic ones.
  - `logger` (`Constants.LOGGER_KEY`): limits of the logs, `{"max-files": 100, "max-file-size-mb": 20, "max-messages": 200}` (these are the defaults). Whole numbers from 1 to 9999; a missing or invalid one uses its default. A value is written only once it is changed.
  - `encryption` (`Constants.ENCRYPTION_KEY`): absent until set up. `{"repository-id": "<uuid>", "protected-master-key": "<Base64, DPAPI>", "passphrase-wrap": {"memory-kib": 65536, "passes": 3, "lanes": 4, "salt": "...", "wrapped-key": "..."}, "recovery-wrap": "..."}`. All but the protected key is meant for `repo.json`. If Windows cannot read the protected key, the state is locked; if anything else is missing or invalid, the settings count as damaged and are never replaced by a new setup. The passphrase and recovery key are never stored or logged.
- If settings cannot be saved (no directory, or the write fails), the app keeps them in memory and the window shows a warning with the path and the reason. It does not fall back to another directory.
- A settings file that cannot be read or parsed (or whose `periodic-backup-sets`, `live-watch-sets`, `logger` or `encryption` is not an object) is never overwritten: the app starts without those settings, and before the first save renames the file to `config.json.bak` (`.bak2`, ... if taken). If the rename fails, nothing is saved.

## Logs

- Directory: `logs` in the settings directory. Without a settings directory, messages only go to the console and the "Logs" tab.
- Every start creates a new file, named after its creation time (`2026-12-30_18-36-12.log`, with `_2`, ... if taken). A file that would exceed the maximum size (20 MB by default) is followed by a new one. After creating a file, the oldest ones beyond the maximum number (100 by default) are deleted; only files with this name format are touched.
- The three limits are `LogSetting`s, loaded in `Main` before the file is started. Lowering one on the "Logs" tab takes effect at once, including deleting the oldest files; a lower file size applies from the next message.
- `Main` starts the file after the single instance check. Messages logged earlier are kept and written then.
- The "Logs" tab keeps the latest messages (200 by default). Stack traces only go to the console and the file.

## Conventions

- Log through `util/Logger`, not `System.out`, `System.err` or `printStackTrace`.
- File and directory access goes through `util/FileHandler`.
- Create and change UI on the Swing event dispatch thread (`SwingUtilities.invokeLater`).
- The tray menu uses AWT components (`PopupMenu`, `MenuItem`); the window uses Swing.
- If `SystemTray` is not supported, no window or tray icon is created.
