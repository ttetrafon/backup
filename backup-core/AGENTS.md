# backup-core

Plain Java library with the code that every client shares: so far the encryption of the [storage protocol](../docs/storage-protocol.md). Used by `../backup-win`, and meant for the Android app too.

## Keeping this file up to date

If your changes make anything here inaccurate or leave out something a future agent needs, update this file as part of the same task.

## Build and test

It has no Gradle wrapper: it is a subproject of `../backup-win`. Run from there:

| Task | Command |
|---|---|
| Build, test and check Android compatibility | `./gradlew :backup-core:build` |
| Test | `./gradlew :backup-core:test` |

The version line in `build.gradle` is written by `npm run sync-version`, see `../AGENTS.md`.

## Constraints

- **Must run on Android 8.0 (API 26) and later.** Java 17 language level, no UI code, and no API that Android lacks. The Animal Sniffer plugin fails the build for unavailable APIs, except `Record`, which the Android build converts. It checks this module's code only, not its dependencies.
- Use Bouncy Castle through its own classes (`org.bouncycastle.crypto`), not as a security provider: Android has a provider of its own with the same name.
- **The format is fixed by the tests.** The fixed values in `EncryptionTest` were made with another implementation. If one fails, the code is wrong, not the value: changing the format makes existing backups unreadable.
- It does not use the network, choose storage locations or log. Callers handle those.

Dependencies: Bouncy Castle (Argon2id, HKDF), zxcvbn (passphrase strength); JUnit 6 for tests.

## Layout

All sources are in the package `com.ttetrafon.crypto`.

| File | Responsibility |
|---|---|
| `Encryption` | Main class, one instance per unlocked repository: creates, wraps and unlocks the master key; encrypts and decrypts files and metadata |
| `Passphrase` | Generates passphrases, checks the strength of the user's own |
| `RecoveryKey` | Generates and validates the backup code |
| `Chunker` | Finds the boundaries of the chunks of a file |
| `ChunkTarget`, `ChunkSource` | Implemented by the caller to upload and download chunks, and to reuse existing ones |
| `FileContents`, `Chunk` | Size, hash and chunks of a file, as stored in an entry |
| `WrappedMasterKey` | The master key encrypted with the passphrase, as stored in `repo.json` |
| `EncryptionException` | Wrong passphrase or key, or damaged data |
| `wordlist.txt` (resources) | The EFF large word list. Changing it does not affect existing passphrases |

## Not implemented

- Protected storage of the master key on the device ; each client provides it (`backup-win` uses DPAPI, in `EncryptionSettings`)
- Reading and writing `repo.json`, and everything else in the protocol
