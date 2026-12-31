# Backup

Monorepo for a backup utility: desktop apps that back up local directories, and the automation that builds the cloud infrastructure they back up to.

## Directory instructions

Each project directory has its own `AGENTS.md`. Before reading or changing files in one of these directories, read its `AGENTS.md`. Read only those that are relevant to the task.

| Directory | Contents | Read when the task involves |
|-----------|----------|-----------------------------|
| `backup-win/` | Windows desktop app (Java, Swing) | [backup-win/AGENTS.md](backup-win/AGENTS.md): the Windows app, its UI, tray behaviour, Gradle build |
| `backup-core/` | Java library shared by the clients: encryption | [backup-core/AGENTS.md](backup-core/AGENTS.md): encryption, keys, passphrases, chunking |
| `aws/` | Amazon Web Services infrastructure automation | [aws/AGENTS.md](aws/AGENTS.md): AWS resources |
| `cf/` | Cloudflare infrastructure automation | [cf/AGENTS.md](cf/AGENTS.md): Cloudflare resources |
| `gc/` | Google Cloud infrastructure automation | [gc/AGENTS.md](gc/AGENTS.md): Google Cloud resources |

A task that spans several directories (for example, connecting the app to a provider) needs each of their files.

## Shared across the repo

- `docs/storage-protocol.md` specifies how clients store files in a cloud bucket and sync through it (design; only the encryption and chunking are implemented, in `backup-core/`). Read it before working on cloud, backup or sync logic, in the app or the infrastructure: [docs/storage-protocol.md](docs/storage-protocol.md).
- The version is owned by the root `package.json`. After changing it, run `npm run sync-version`. The script (`scripts/sync-version.js`) writes it into every `build.gradle`, `build.gradle.kts` and `Constants.java` in the repo, skipping dot directories, `node_modules`, `build` and `bin`.
- `.vscode/launch.json` holds the run configurations.

## Keeping these files up to date

If your changes make an `AGENTS.md` inaccurate or incomplete, update it as part of the same task:

- changes inside a project directory: that directory's `AGENTS.md`
- a project directory added, renamed or removed, or a change to something shared across the repo: this file

Changes that do not affect anything described need no update.
