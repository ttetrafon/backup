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

| Task  | Command              |
|-------|----------------------|
| Run   | `./gradlew run`      |
| Build | `./gradlew build`    |
| Test  | `./gradlew test`     |

- Gradle 9.8.0 (wrapper). The IDE project uses JDK 27; `build.gradle` does not pin a toolchain.
- `Main` uses an instance-less `static void main()` (no arguments, not public), so it needs a JDK that supports this.
- The JVM flag `--enable-native-access=ALL-UNNAMED` is needed for FlatLaf. It is set in `build.gradle` and in the VS Code launch configuration (`../.vscode/launch.json`); keep both in step.
- Dependencies: FlatLaf 3.6, Gson 2.15.0; JUnit 6 is configured for tests, but there are no tests yet (`src/test` does not exist).

## Versioning

The version is owned by the root `../package.json`. Do not edit it by hand in this directory. Change it there, then run `npm run sync-version` from the repo root, which rewrites:

- the unindented `version = '...'` line in `build.gradle`
- `APP_VERSION` in `Constants.java`

The window title shows `APP_VERSION`.

## Layout

All sources are under `src/main/java/com/ttetrafon/`.

| Path | Responsibility |
|------|----------------|
| `Main.java` | Entry point: loads settings, enforces single instance, sets the look and feel, creates the window and tray icon |
| `Constants.java` | App version and file names (`CONFIG_FILE`) |
| `window/MainWindow.java` | Main frame with the tabs; hides to tray on close or minimise |
| `window/PeriodicBackupPanel.java` | "Periodic Backup" tab; owns the directory list model |
| `window/AddDirectoryPanel.java` | Path field, "Browse..." and "Add Selected"; validates the directory |
| `window/DirectoryListPanel.java` | Multi-select directory list; removal by button or Delete key |
| `window/Singleton.java` | Single instance lock on loopback port 47553; a second launch asks the first to show its window |
| `watcher/WatchedDirectoriesModel.java` | Sorted (case-insensitive), duplicate-free `ListModel<Path>` |
| `backup/Orchestrator.java` | Creates a `Backuper` and a `Watcher` from two directory models |
| `backup/Backuper.java` | Periodic backup of changed files (stub) |
| `backup/Watcher.java` | Real-time backup on file changes (stub) |
| `backup/Helper.java` | Empty |
| `cloud/CloudProvider.java`, `cloud/Aws.java` | Provider interface and AWS implementation (both empty) |
| `util/FileHandler.java` | All file and directory access: path parsing, directory checks and creation, local app data location, UTF-8 read and write; reports failure by return value (`null` / `false`) instead of throwing |
| `util/LocalSettings.java` | Settings singleton; creates the settings directory and reads the settings file at startup |

The tray icon image is `src/main/resources/icon.png`.

## Current state

Working:

- Tray icon with "Open", "Backup Now" and "Exit"; clicking the icon opens the window
- Single instance behaviour
- Loading local settings at startup (see **Local settings**)
- Adding and removing directories on the "Periodic Backup" tab (in memory only)

Not implemented:

- The "Main", "Live Watch" and "Cloud Provider" tabs are empty panels
- "Backup Now" has no action listener
- No backup, file watching or upload logic; `Orchestrator` is never instantiated
- Nothing is saved: `LocalSettings` only reads, and no setting key is used yet

Known issue:

- "Exit" has two action listeners in `Main.java`. The first calls `System.exit(0)`, so the second (which releases the single instance lock and removes the tray icon) never runs.

## Local settings

- Directory: `%LOCALAPPDATA%\system-intelligence\Backup\` (falls back to `{user.home}\AppData\Local` if the variable is unset). Created at startup if missing.
- File: `config.json` (`Constants.CONFIG_FILE`), UTF-8, strict JSON with an object at the top level. Parsed with Gson. No keys are defined yet.
- The file is optional and is not created at startup.
- If the directory cannot be created, or the file cannot be read or parsed, the app logs to stderr and starts with no settings. `LocalSettings.directory()` is empty only in the first case.

Planned, to implement together with saving (agreed, not yet built):

- If settings cannot be saved (no directory, or it is not writable), keep running with them in memory and show a warning in the window with the path, the reason, and that changes will be lost on exit. Do not fall back to another directory.
- Never overwrite a settings file that could not be read or parsed: rename it first (for example to `config.json.bak`), and if the rename fails, do not save.

## Conventions

- File and directory access goes through `util/FileHandler`.
- Create and change UI on the Swing event dispatch thread (`SwingUtilities.invokeLater`).
- The tray menu uses AWT components (`PopupMenu`, `MenuItem`); the window uses Swing.
- If `SystemTray` is not supported, no window or tray icon is created.
