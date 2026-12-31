package com.ttetrafon.crypto;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The fixed values were made with another implementation (Node.js crypto). Changing them breaks existing backups. */
class EncryptionTest {

    private static final UUID REPOSITORY = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff");
    private static final byte[] HELLO = "hello".getBytes(StandardCharsets.UTF_8);
    private static final String HELLO_HASH = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";
    private static final int MIB = 1 << 20;

    private final Encryption encryption = new Encryption(REPOSITORY, fixedMasterKey());
    private final Map<String, byte[]> bucket = new HashMap<>();

    // ---- Fixed values ----

    @Test
    void unwrapsFixedPassphraseWrap() throws Exception {
        WrappedMasterKey wrapped = new WrappedMasterKey(65536, 3, 4, "CQkJCQkJCQkJCQkJCQkJCQ==",
                "BwcHBwcHBwcHBwcHDxzvJpJavKewbax2uPqvUdtsnSfD1y5qN00h3McUZF8ElcpHZ8YRRWGT6HEpyABF");
        // The accent typed as a separate character, and a space at the end.
        String passphrase = "cafe\u0301 correct horse battery staple ";
        assertArrayEquals(fixedMasterKey(),
                Encryption.unlockWithPassphrase(REPOSITORY, wrapped, passphrase).masterKey());
    }

    @Test
    void unwrapsFixedRecoveryWrap() throws Exception {
        String wrapped = "BwcHBwcHBwcHBwcH+HH8Q4m7vRp1EzlTmOxX/Kb3YheJMFJNt+YBW9GIX93ZFuN5kaYlLoVJFnn/6ro7";
        String key = "MPJT-B9D5-MPJT-B9D5-MPJT-B9D5-MPJT-B9D5-MPJT-B9D5-MPJT-B9D5-MPJZ-S2V4";
        assertArrayEquals(fixedMasterKey(),
                Encryption.unlockWithRecoveryKey(REPOSITORY, wrapped, key).masterKey());
    }

    @Test
    void decryptsFixedMetadata() throws Exception {
        byte[] encrypted = Base64.getDecoder().decode("BwcHBwcHBwcHBwcHK9FfSPIYClRrzYKK+jgzXihF0q3s");
        assertArrayEquals(HELLO, encryption.decryptMetadata("heads/x", encrypted));
    }

    @Test
    void decryptsFixedChunk() throws Exception {
        Chunk chunk = new Chunk("ab".repeat(16), HELLO.length, HELLO_HASH);
        bucket.put("objects/ab/" + chunk.id(),
                Base64.getDecoder().decode("BwcHBwcHBwcHBwcHGLhnuSvaZRb3oh8/9vgpf4OvbI1R"));
        assertArrayEquals(HELLO, decrypt(new FileContents(HELLO.length, HELLO_HASH, List.of(chunk))));
    }

    @Test
    void splitsAtFixedBoundaries() throws Exception {
        byte[] data = new byte[40 * MIB];
        for (int i = 0; i < data.length / 32; i++) {
            byte[] block = Encryption.sha256(ByteBuffer.allocate(4).putInt(i).array());
            System.arraycopy(block, 0, data, i * 32, 32);
        }
        assertEquals(List.of(1073508, 4219552, 4691306, 4326123, 5351369, 4542830, 4713780, 5001053, 5954805, 2068714),
                encrypt(data).chunks().stream().map(Chunk::size).toList());
    }

    // ---- Master key ----

    @Test
    void newRepositoryUnlocksWithBothSecrets() throws Exception {
        Encryption created = Encryption.create(REPOSITORY);
        String passphrase = Passphrase.generate();
        String recoveryKey = RecoveryKey.generate();
        WrappedMasterKey byPassphrase = created.wrapWithPassphrase(passphrase);
        String byRecoveryKey = created.wrapWithRecoveryKey(recoveryKey);

        assertArrayEquals(created.masterKey(),
                Encryption.unlockWithPassphrase(REPOSITORY, byPassphrase, passphrase).masterKey());
        assertArrayEquals(created.masterKey(),
                Encryption.unlockWithRecoveryKey(REPOSITORY, byRecoveryKey, recoveryKey).masterKey());
        assertFalse(java.util.Arrays.equals(created.masterKey(), Encryption.create(REPOSITORY).masterKey()));

        assertThrows(EncryptionException.class,
                () -> Encryption.unlockWithPassphrase(REPOSITORY, byPassphrase, passphrase + "x"));
        assertThrows(EncryptionException.class,
                () -> Encryption.unlockWithPassphrase(UUID.randomUUID(), byPassphrase, passphrase));
        assertThrows(EncryptionException.class,
                () -> Encryption.unlockWithRecoveryKey(REPOSITORY, byRecoveryKey, RecoveryKey.generate()));
    }

    @Test
    void rejectsWeakPassphraseAndExcessiveSettings() {
        assertThrows(IllegalArgumentException.class, () -> encryption.wrapWithPassphrase("password123"));
        WrappedMasterKey excessive = new WrappedMasterKey(Integer.MAX_VALUE, 3, 4, "", "");
        assertThrows(EncryptionException.class,
                () -> Encryption.unlockWithPassphrase(REPOSITORY, excessive, "x"));
    }

    // ---- Files ----

    @Test
    void filesOfAllSizesRoundTrip() throws Exception {
        for (int size : new int[]{0, 1, MIB, MIB + 1, 8 * MIB, 20 * MIB + 3}) {
            byte[] data = randomData(size);
            FileContents file = encrypt(data);
            assertEquals(size, file.size());
            assertEquals(size == 0, file.chunks().isEmpty());
            assertArrayEquals(data, decrypt(file));
        }
    }

    @Test
    void insertionUploadsOnlyTheChunksAroundIt() throws Exception {
        byte[] data = randomData(60 * MIB);
        FileContents before = encrypt(data);
        byte[] changed = new byte[data.length + 1];
        System.arraycopy(data, 0, changed, 0, 100);
        System.arraycopy(data, 100, changed, 101, data.length - 100);

        int objectsBefore = bucket.size();
        FileContents after = encryption.encryptFile(new ByteArrayInputStream(changed), new ChunkTarget() {
            @Override
            public void upload(String objectKey, byte[] encrypted) {
                bucket.put(objectKey, encrypted);
            }

            @Override
            public Chunk findExisting(int size, String hash) {
                return before.chunks().stream()
                        .filter(chunk -> chunk.size() == size && chunk.hash().equals(hash)).findFirst().orElse(null);
            }
        });
        assertTrue(bucket.size() - objectsBefore < before.chunks().size() / 2);
        assertEquals(before.chunks().get(before.chunks().size() - 1), after.chunks().get(after.chunks().size() - 1));
        assertArrayEquals(changed, decrypt(after));
    }

    @Test
    void repeatedContentsAreUploadedOnce() throws Exception {
        byte[] zeros = new byte[32 * MIB];
        FileContents file = encrypt(zeros);
        assertEquals(4, file.chunks().size());
        assertEquals(1, bucket.size());
        assertArrayEquals(zeros, decrypt(file));
    }

    @Test
    void usesLocalChunksOnlyIfTheyMatch() throws Exception {
        byte[] data = randomData(1000);
        FileContents file = encrypt(data);
        assertArrayEquals(data, decryptWithLocal(file, data, false));
        assertArrayEquals(data, decryptWithLocal(file, randomData(999), true));
    }

    @Test
    void detectsChangedOrSwappedData() throws Exception {
        FileContents file = encrypt(randomData(1000));
        String key = file.chunks().get(0).objectKey();
        byte[] original = bucket.get(key);

        byte[] damaged = original.clone();
        damaged[500] ^= 1;
        bucket.put(key, damaged);
        assertThrows(EncryptionException.class, () -> decrypt(file));

        bucket.put(key, new byte[5]);
        assertThrows(EncryptionException.class, () -> decrypt(file));

        FileContents other = encrypt(randomData(1000));
        bucket.put(key, bucket.get(other.chunks().get(0).objectKey()));
        assertThrows(EncryptionException.class, () -> decrypt(file));

        bucket.put(key, original);
        assertThrows(EncryptionException.class,
                () -> decrypt(new FileContents(file.size(), HELLO_HASH, file.chunks())));
    }

    @Test
    void metadataIsBoundToItsKeyAndNeverEncryptedTheSameWay() throws Exception {
        byte[] encrypted = encryption.encryptMetadata("heads/a", HELLO);
        assertArrayEquals(HELLO, encryption.decryptMetadata("heads/a", encrypted));
        assertThrows(EncryptionException.class, () -> encryption.decryptMetadata("heads/b", encrypted));
        assertFalse(java.util.Arrays.equals(encrypted, encryption.encryptMetadata("heads/a", HELLO)));
    }

    // ---- Passphrases and recovery keys ----

    @Test
    void generatedPassphrasesAreStrong() {
        assertEquals(7776, new HashSet<>(Passphrase.readWords()).size());
        for (int i = 0; i < 50; i++) {
            assertTrue(Passphrase.isStrong(Passphrase.generate()));
        }
    }

    @Test
    void weakPassphrasesAreRejected() {
        for (String weak : List.of("", "   ", "password", "P@ssw0rd123!", "qwertyuiopasdf", "aaaaaaaaaaaaaaaaaaaaaaaa",
                "iloveyou2026", "12345678901234567890")) {
            assertFalse(Passphrase.isStrong(weak), weak);
            assertTrue(Passphrase.strengthPercent(weak) < 100, weak);
        }
        assertEquals(100, Passphrase.strengthPercent("vK9#qLm2$xTz7!wRb4"));
    }

    @Test
    void recoveryKeyToleratesFormattingButNotMistakes() {
        String key = RecoveryKey.generate();
        assertTrue(key.matches("([0-9A-Z]{4}-){13}[0-9A-Z]{4}"));
        String retyped = key.toLowerCase().replace("-", " ").replace('0', 'o').replace('1', 'l');
        assertArrayEquals(RecoveryKey.parse(key), RecoveryKey.parse(retyped));
        assertEquals(key, RecoveryKey.format(RecoveryKey.parse(key)));

        assertFalse(RecoveryKey.isValid((key.charAt(0) == 'A' ? "B" : "A") + key.substring(1)));
        assertFalse(RecoveryKey.isValid(key.substring(1)));
        assertFalse(RecoveryKey.isValid(""));
    }

    // ---- Helpers ----

    private static byte[] fixedMasterKey() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) key[i] = (byte) i;
        return key;
    }

    private static byte[] randomData(int size) {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        return data;
    }

    private FileContents encrypt(byte[] data) throws IOException {
        return encryption.encryptFile(new ByteArrayInputStream(data), bucket::put);
    }

    private byte[] decrypt(FileContents file) throws IOException, EncryptionException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        encryption.decryptFile(file, bucket::get, out);
        return out.toByteArray();
    }

    private byte[] decryptWithLocal(FileContents file, byte[] local, boolean expectDownload) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean[] downloaded = {false};
        encryption.decryptFile(file, new ChunkSource() {
            @Override
            public byte[] download(String objectKey) {
                downloaded[0] = true;
                return bucket.get(objectKey);
            }

            @Override
            public byte[] readLocal(Chunk chunk) {
                return local;
            }
        }, out);
        assertEquals(expectDownload, downloaded[0]);
        return out.toByteArray();
    }
}
