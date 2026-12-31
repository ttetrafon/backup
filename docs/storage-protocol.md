# Storage protocol

How backup clients store files in a cloud bucket, and stay up to date with each other, using nothing but the bucket: no server, queue or database.

**Status: design. Only [encryption](#encryption) and [chunking](#chunking) are implemented, in `backup-core/`.** Format version: 1. Every client and every provider must follow the same format, so change this file before changing the behaviour it describes.

## Principles

1. **File data is immutable.** It is added and eventually cleaned up, never overwritten.
2. **Each client publishes only its own state.** Every client reads all states and merges them with the same deterministic rules, so they all reach the same result without a leader or locks. The few exceptions are listed under [Bucket layout](#bucket-layout).
3. **Data first, pointer last.** File data is uploaded first, then the log, then the head. A crash leaves unused objects, never a broken state.
4. **When in doubt, keep data.** An uncertain case produces an extra copy, never a deletion.

## Terms

| Term | Meaning |
|---|---|
| Repository | One bucket (or one prefix in a bucket) in this format |
| Device | One installation of a client, identified by a random UUID |
| Set | A group of roots that are backed up together, identified by a UUID |
| Root | One directory of a set, identified by a UUID |
| Entry | One version of one file, or the marker of its deletion |
| Chunk | An encrypted piece of a file's contents |
| Index | A client's local record of the merged state and of the files it has on disk |
| Current / superseded | An entry that no other entry replaces / one that has been replaced |
| Storage time | Time from the provider (`Last-Modified` or `Date` headers), never the client's clock |

## Bucket layout

| Key | Contents | Writes |
|---|---|---|
| `repo.json` | Format version, repository ID, key derivation settings, wrapped master keys, and encrypted shared settings (retention period) | Created once; replaced conditionally by any client |
| `sets/<setId>` | Set name, filter, and the ID and name of each root | Created once; replaced conditionally by any client |
| `devices/<deviceId>` | Copy of the device's own settings, see [Device settings](#device-settings) | Created once; replaced conditionally by its device |
| `heads/<deviceId>` | See below | Replaced conditionally by its device; by another only to retire it |
| `logs/<deviceId>/<setId>/<seq>` | A batch of entries published by the device | Create-only, by its device |
| `checkpoints/<deviceId>/<setId>/<seq>` | All entries the device still retains, up to log `<seq>` | Create-only, by its device |
| `objects/<xx>/<chunkId>` | One chunk; `<chunkId>` is random and `<xx>` is its first two characters | Create-only, by any client |

`<seq>` is a zero-padded number, so that keys list in order. Everything is encrypted except what is needed to unlock `repo.json`.

A **head** holds the device name, a random `writeId`, a head number that always increases, the device's last used counter, and for each linked set: the latest log and checkpoint numbers, and the log number up to which the device has read each other device.

### Conditional writes

- **Create-only** is `If-None-Match: *`; **conditional replace** is `If-Match: <etag>`.
- A write can succeed even though its response is lost, and the retry then fails with 412. After a 412, read the object: if it has the `writeId` of this attempt, the write succeeded. Logs and checkpoints carry one too.

## Sets shared between computers

The app's own set identifiers are local numbers that can be reused, and its directories are absolute paths. Neither means anything on another computer, so:

- a local set is linked to a set ID
- each device maps every root to a directory of its own, for example `C:\Photos` on one and `D:\Pictures` on another; a root without a directory is not synced on that device
- a file is identified by set, root and relative path, with `/` separators and in Unicode NFC
- paths that differ only by case are the same file in every client, since Windows cannot hold both. A rename that changes only case is a new version

| Shared by all devices | Set on each device |
|---|---|
| Set ID and name | Active state and sync type |
| Roots (ID and name) | Which roots it syncs, and the directory for each |
| Filter | Periodic or live watch, and the timings |
| Files and their history | |

The retention period is shared by the whole repository.

Skipping a root or removing a set on a device stops tracking it there. It does **not** delete anything from the cloud or affect other devices.

### Filter

A set has one filter, the same on every device and for all its roots. There are no filters per device: a device that needs less skips a root, and files that need different rules go in a root of another set.

- **Reading:** a device gets `sets/<setId>` (with `If-None-Match`) before each scan, and again before publishing. If the filter has changed since the scan, it scans again. If it cannot be read, or has a rule that is not valid, the set is paused.
- **Changing:** the device replaces `sets/<setId>` conditionally, then its head, so that devices checking for changes notice. If another device changed the set first, show its version and keep the unsaved text. Changing the filter needs a connection.
- **Files that become excluded** stay where they are, on every device and in the cloud. From then on their changes and deletions are neither published nor applied, and devices that do not have them do not download them. Their last version stays current, so it can still be restored.
- **Files that become included again** continue from the version in the index, with the normal merge rules.

### Joining a set

1. Choose a set from the cloud. Its name, roots and filter are shown.
2. For each root, choose a local directory or skip it.
3. Choose the sync type, and periodic (with timings) or live watch.
4. The first sync follows [these rules](#first-sync-of-a-directory-that-already-has-files), so nothing is deleted.

Linking an existing local set to a new cloud set shares its name, directories and filter. Any device can add a root to a set later; other devices skip it until they choose a directory for it.

### Device settings

Each device keeps an encrypted copy of its own settings in `devices/<deviceId>`: its name, linked sets, root directories, timings, active states and sync types. It updates the copy when they change. The local settings are the ones in use; the copy is never applied by itself. It does not contain credentials, the passphrase or keys.

To replace a computer, the new one connects to the repository, chooses the old device and copies its settings, **under a new device ID**. Directories that do not exist there have to be chosen again or created, and sets start inactive until confirmed. The copy is kept when a device is retired, so this also works later.

## Entries

| Field | Notes |
|---|---|
| `root`, `path` | Identity of the file |
| `version` | Version vector: `{deviceId: counter}` |
| `author` | Device that made this version |
| `deleted` | True for a deletion marker |
| `size`, `modified`, `hash` | SHA-256 of the contents |
| `chunks` | Ordered list of `{id, size, hash}`, one for each chunk. `size` and `hash` (SHA-256) are those of the contents before encryption |
| `publishedAt` | Storage time |

To publish a change, a device takes the vector of the version it had locally and sets its own counter in it to its next one. The counter covers the whole device and **never restarts**, so a file that is deleted and created again always looks newer than its old versions.

Vector X **includes** Y if each counter in X is at least the one in Y. If neither includes the other, the versions are **concurrent**: each was made without knowledge of the other.

## Chunking

Files are split by **content-defined chunking**: the contents decide where a chunk ends, not the position in the file. After an insertion or deletion the boundaries soon fall in the same places again, so only the chunks around the change are new.

| Size | Value |
|---|---|
| Minimum | 1 MiB, except for the last chunk of a file |
| Target | 4 MiB |
| Maximum | 8 MiB |

A file of up to 1 MiB is a single chunk, and an empty file has none.

**Finding boundaries** (FastCDC with a gear hash). For each chunk:

1. Skip the first 1 MiB and start with `h = 0`, an unsigned 64-bit number.
2. For each following byte `b`, set `h = (h << 1) + gear[b]`, modulo 2^64.
3. End the chunk after this byte if the highest 24 bits of `h` are zero, or the highest 20 bits once the chunk, including this byte, is over 4 MiB.
4. End it in any case at 8 MiB, or at the end of the file.

`gear` is a table of 256 64-bit numbers (big-endian, in order) taken from 2,048 bytes of HKDF output, see [Encryption](#encryption). It is the same for every device of a repository but unknown to the provider, which makes it harder to recognise a known file by its chunk sizes.

Clients have to find the same boundaries to reuse each other's chunks, but not to read files: an entry lists its chunks, so any split can be put together again. Chunking can therefore change later without a new format, at the cost of uploading changed files in full once.

**Using the chunks**

- **Upload:** read, encrypt and upload the file chunk by chunk, without holding all of it in memory. A chunk whose size and hash match one that may be [reused](#history-and-cleanup) is not uploaded; the entry lists the existing ID.
- **Download:** take the chunks that the local version of the file already has from there, after checking their hashes, and download only the others.
- **Resume:** an interrupted transfer continues with the chunks that are missing.
- **Index:** it holds the chunk list of each local file, so that both can be decided without reading the cloud again.

The client still reads the whole local file to find which chunks have changed. This uses the disk, but not the network.

## Sync cycle

1. **Look for changes.** List `heads/` and compare ETags with the last ones seen.
2. **Read.** For each changed device, read its new logs, or its checkpoint if those logs are gone. If an object is missing, read the head again: the device has compacted in the meantime.
3. **Scan.** Read the set's current filter, then compare the local files with the index by size and modified time, and by hash where those differ. A missing file counts as deleted only if the index says it was on this device.
4. **Merge** remote and local changes with the [merge rules](#merge-rules).
5. **Apply.** Build the new version in a temporary file next to the target, from local and downloaded [chunks](#chunking), verify the hash, check that the target has not changed since the scan, then move it into place. Replaced and deleted files go to a local trash.
6. **Publish.** Upload the chunks that are not in the cloud yet, write the log, then replace the head. If a file changes while it is being read, leave it for the next cycle.

Periodic sets run this at their timings. Live watch sets run it after file events, waiting a few seconds for them to settle, and look for remote changes every minute. If file events are lost, scan everything.

Progress through a head's read positions is written only when the device publishes something, or once a day. Otherwise every update would look like a change to the other devices, which would update theirs in turn, without end. The daily write also shows that the device is still in use.

## Merge rules

For two versions of the same file:

| Situation | Result |
|---|---|
| One vector includes the other | The including version wins |
| Concurrent, same contents (or both deleted) | One version with the combined vector |
| Concurrent, one edited and one deleted | The edit wins, with the combined vector |
| Concurrent, different contents | The winner gets the combined vector; the loser becomes a conflict copy |

The winner is the one with the later `modified`, then the higher `author`, then the higher `hash`. The order is the same everywhere, so any number of versions can be merged in any sequence. Clocks only decide which version keeps the file name, so a wrong clock cannot lose data.

A **conflict copy** is named after the losing version, for example `report (conflict LAPTOP 3fa9c1).docx`, using its author's name and the start of its hash. It keeps the loser's vector. Clients that resolve the same conflict separately therefore create the same file, and deleting the copy later is not undone.

The device that resolves a conflict publishes both results.

### First sync of a directory that already has files

- Same contents as the current version: adopt it.
- Same contents as a retained older version: treat it as that version, and update it.
- Other contents: treat it as concurrent.
- Not in the cloud: publish it.
- Nothing is deleted.

## Sync types

| Type | Behaviour |
|---|---|
| Two-way | The full cycle |
| Upload | Reads and publishes, never changes local files. If another device changed the same file, a conflict copy appears in the cloud only |
| Download | Reads and applies, never publishes entries (it still writes its head). A file edited locally is kept as a local conflict copy when a new version replaces it. A file deleted locally is downloaded again |

## History and cleanup

Superseded versions, including those of deleted files, can be restored for the retention period: 30 days by default, at least 14. The period starts when the replacing version is published. The state at a past time is the merge of all entries with `publishedAt` up to that time. Restoring publishes the old version as a new change.

**Compaction.** Each device compacts its own logs: write the checkpoint, replace the head, then delete the old logs and checkpoints. It leaves out:

- superseded entries past the retention period
- deletion markers past the retention period, once every active device linked to the set has read them **and** no device still holds an older version of that file. Without the second condition, the older version would come back

**Chunk cleanup.** Any client may do this, and several at once do no harm. It deletes a chunk only if:

- no retained entry of any device uses it, and
- it is more than 7 days old by storage time.

It stops if the state of any device cannot be read or decrypted, and starts again if a run takes more than a day after listing the heads.

These rules make cleanup safe while others upload:

- An upload that is not published within 5 days is abandoned, and its chunks are not used later.
- Contents that are uploaded again get a new chunk ID, so nothing can start using a chunk that is about to be deleted.
- A client reuses an existing chunk only if a current entry uses it, or a superseded one with at least 7 days of retention left. It must publish within the same 5 days.

**Retiring devices.** A device whose head is over 90 days old is retired by any other client: publish copies of its retained entries unchanged, then conditionally replace its head with a "retired" marker, then delete its logs and checkpoints. The marker stays, because deleting a head cannot be made conditional. A returning device finds the marker, takes a new ID and rejoins with its index, using the first sync rules for files that the cloud no longer knows.

## Encryption

### Keys

- A random 256-bit master key is created with the repository. `repo.json` holds it wrapped twice: with a key derived from the passphrase (Argon2id), and with one derived from a recovery key (random, 256 bits, shown once at setup).
- Separate keys for chunks, for metadata and for the `gear` table of [chunking](#chunking) are derived from the master key with HKDF-SHA256, each with its own label.
- Each device keeps the master key locally, protected by the system: DPAPI on Windows, a Keystore key on Android. The passphrase is needed only when a device joins, not at every start.

### Passphrase

- The app generates it at setup: six random words from a list of 7,776, about 77 bits. The user can change it then or later. One chosen by the user must pass a strength check, because anyone who obtains `repo.json` can try passphrases offline.
- Changing it only wraps the master key again. It does not lock out someone who already has the master key, or an old copy of `repo.json` and the old passphrase; that takes a new repository.
- Any device that still has the master key can set a new passphrase and a new recovery key, without knowing the old ones.
- Argon2id starts at 64 MiB of memory, 3 passes and 4 lanes. Every device has to be able to use the same settings, so the memory is limited by what an Android app can use. They are stored in `repo.json` and can be raised when the passphrase changes.

The user moves only the passphrase and the bucket credentials to a new device, never a key file, and is solely responsible for keeping the passphrase and recovery key. **If both are lost, and no device still has the master key, so is the backup.**

### Local copy of `repo.json`

Each device keeps the repository ID and both wrapped master keys in its local settings, so that it can be unlocked again without a connection. The copy in the bucket is the authoritative one; the local one is a cache.

- **Creating:** the device that sets up the encryption has only the local copy until it is connected to a bucket. It then creates `repo.json` from it (create-only). If the bucket already has one, the device must join that repository instead, and never replaces it.
- **Changing the passphrase or recovery key:** replace `repo.json` conditionally, and update the local copy only after that has succeeded. This needs a connection. If another device changed it first, read the new version, update the local copy and ask the user again.
- **Refreshing:** a device gets `repo.json` (with `If-None-Match`) when it starts and at least once a day, and updates its local copy if it has changed. Until then, a device that gets locked would still expect the old passphrase. It also gets it before unlocking, if there is a connection.
- **A different repository ID** in `repo.json` means that the bucket holds another repository: stop, and leave the local copy as it is.

The locally protected master key is never part of `repo.json`.

### Objects

- Objects are encrypted with AES-256-GCM and a random 96-bit nonce stored in front of the data. The repository ID, object key and format version are authenticated, so objects cannot be swapped.
- Each chunk is encrypted separately, so it can be uploaded, downloaded and verified without the rest of its file.
- The provider can still see sizes, counts, times, and device and set IDs.

### Exact format

| Item | Value |
|---|---|
| Encrypted object | Nonce (12 bytes), encrypted contents, tag (16 bytes) |
| Authenticated data | Format version, repository ID (lower case) and object key, joined by line feeds, in UTF-8. The wrapped master keys use `repo.json#passphrase` and `repo.json#recovery` as object keys |
| HKDF-SHA256 | No salt; the info is the label: `chunks`, `metadata` and `gear` from the master key, `recovery` from the recovery key |
| Argon2id | Version 1.3, random 16-byte salt, 32-byte output |
| Passphrase | Unicode NFC, without spaces at the start and end, in UTF-8 |
| Recovery key | 32 random bytes and the first 3 bytes of their SHA-256, in Crockford's Base32: 14 groups of 4 characters |
| Chunk ID | 16 random bytes in lower case hexadecimal |

### Quantum computers

They mainly threaten public-key cryptography, and this format uses none: AES-256, SHA-256, HKDF and Argon2id are considered safe against them. A post-quantum algorithm (such as ML-KEM) would only be needed if devices exchanged keys using public keys.

### Libraries

AES-GCM and SHA-256 are built into both the JDK and Android. Bouncy Castle is the expected dependency for Argon2id, which the JDK lacks, and for HKDF, so that both platforms use the same code.

The Windows and Android apps should share encryption, chunking and the protocol in one plain Java module, without UI code or APIs that Android does not have. Fixed test vectors for chunk boundaries, key derivation and encryption keep all clients compatible.

## Safety rules

| Case | Behaviour |
|---|---|
| Root directory missing, such as an unplugged drive | Pause that root; never treat its files as deleted |
| Many deletions at once (default: over 50 files and 25% of a root) | Pause and ask, both before publishing and before applying |
| The head was changed by someone else | Another installation uses this device ID. Take a new ID, and publish unpublished changes under it |
| A head number is lower than one already seen | Warn and stop: the bucket has been rolled back |
| Unknown format version | Do not write |
| File locked by another program | Skip it, log it, retry in the next cycle |
| File name not valid on this system | Skip it and log it |

## Walkthroughs

| Scenario | Outcome |
|---|---|
| **Two devices edit a file while offline** | From `{A:4}`, A publishes `{A:5}` and B `{A:4,B:9}`. They are concurrent: the winner becomes `{A:5,B:9}` and the other a conflict copy |
| **A edits, B deletes** | Concurrent, so the edited file stays and returns on B |
| **Three devices in conflict**, winning order A, B, C | One client merges A and B, another B and C. Merging those results gives A with all counters, plus copies of B and C. The copies of B have the same name and contents, so they combine |
| **Bytes are inserted near the start of a large file** | The chunks around the insertion are new and are uploaded. The later ones keep their contents, so the new entry lists their existing IDs, and other devices download only the new ones |
| **Crash after uploading chunks** | Nothing refers to them. The client resumes within 5 days, or cleanup removes them |
| **Crash after writing the log** | Others do not read past the head. On restart the device finds the log by its `writeId` and replaces the head |
| **Crash after replacing the head** | The change is published. The device finds its `writeId` in the head and updates its index |
| **Cleanup during an upload** | New chunks are under 7 days old. Reused ones have retention left for longer than the upload may take |
| **Device returns after 90 days** | It finds the marker and takes a new ID. Its files update normally, because its version vectors are still valid. A file deleted elsewhere whose marker has expired is published again: unwanted, but not lost |
| **The filter changes while another device is offline** | The device reads the new filter before its next scan, so newly excluded files are not published. Those it already has stay on it |
| **Replaced computer** | The new one copies the old settings under a new ID and downloads the files. The old ID is retired after 90 days |
| **Passphrase and recovery key are lost** | A device that still has the master key sets new ones. Without such a device, the backup cannot be read |
| **Cloned computer** | The first to publish keeps the ID. The other's conditional replace fails and the `writeId` is not its own, so it takes a new ID |

## Provider interface

| Operation | R2 and S3 | Google Cloud Storage |
|---|---|---|
| Get | `GetObject` | Get |
| Create only | `PutObject`, `If-None-Match: *` | `ifGenerationMatch=0` |
| Replace if unchanged | `PutObject`, `If-Match` | `ifGenerationMatch=<generation>` |
| List by prefix, with version tag and time | `ListObjectsV2` | List |
| Delete | `DeleteObject` | Delete |

The version tag (an ETag or generation) is opaque to the rest of the client. R2 and S3 can share one implementation.

## Cloudflare R2

Checked against the documentation on 2026-12-31.

| Needed | R2 |
|---|---|
| Conditional writes | Supported by `PutObject` and evaluated atomically; failure is 412 ([S3 API](https://developers.cloudflare.com/r2/api/s3/api/), [consistency](https://developers.cloudflare.com/r2/reference/consistency/)) |
| Consistency | Reads, deletes and listings are strongly consistent. Use the S3 endpoint, not a custom domain with caching ([consistency](https://developers.cloudflare.com/r2/reference/consistency/)) |
| Conditional delete | Not documented; the protocol does not need it |
| ETag and time in listings | **Not stated in the pages checked: test this first.** Otherwise, get each head with `If-None-Match` |
| Writes to one key | 1 per second, then 429 ([limits](https://developers.cloudflare.com/r2/platform/limits/)). Only heads could reach this, so publish in batches |
| Object versioning | Not implemented ([S3 API](https://developers.cloudflare.com/r2/api/s3/api/)); history comes from this protocol |

**Credentials.** Use one "Object Read & Write" token per device, limited to the bucket ([tokens](https://developers.cloudflare.com/r2/api/tokens/)), so that each can be revoked. On Windows, store it encrypted with DPAPI. Tokens cannot be limited to a prefix, so the single-writer rules are a convention between trusted devices, not a protection.

**Bucket lock.** A 7-day age rule on `objects/` ([bucket locks](https://developers.cloudflare.com/r2/buckets/bucket-locks/)) fits the cleanup rule and stops new chunks from being deleted or overwritten. A longer one protects more, if cleanup skips locked chunks (error 409).

**Cost** ([pricing](https://developers.cloudflare.com/r2/pricing/)). Each month 1 million Class A operations (writes, listings), 10 million Class B (reads) and 10 GB are free. Beyond that, Class A costs $4.50 per million and Class B $0.36. Deletes and egress are free.

- Checking every minute takes about 43,200 listings per device per month (30 days). Five devices make 216,000, which is within the free tier, or about $0.97 beyond it.
- A first backup of 100,000 small files takes about 100,000 writes, or $0.45 beyond it.
- A first backup of 1 TB of large files takes roughly 250,000 writes for its chunks, or $1.13 beyond it.

## Limits of having no service

- Changes arrive by checking for them, not instantly.
- Every device is fully trusted. A stolen token can delete whatever a bucket lock does not cover, and a stolen token with the passphrase can read everything.
- A file that is always changing, such as a busy database or virtual disk, may never be backed up, because it is left for the next cycle each time. Reading from a volume snapshot (VSS on Windows) could solve this later.
- Many small files mean many requests. Packing them together is left for a later format version.
- Nothing notices a device that has stopped backing up, unless another client shows the age of its head.

## Suggested build order

1. R2 provider, encryption, chunking, upload and restore on one device
2. History, compaction and cleanup
3. Several devices: joining sets, shared filters, device settings, merging, conflicts, download and two-way
4. Timings and live watch
5. AWS and Google Cloud

The merge rules, chunking and cleanup need automated tests from the start, using an in-memory provider that can fail or lose a response at any step, with the walkthroughs above as cases.
