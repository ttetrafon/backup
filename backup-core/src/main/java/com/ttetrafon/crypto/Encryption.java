package com.ttetrafon.crypto;

import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.bouncycastle.crypto.params.HKDFParameters;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The encryption of one repository, unlocked with its master key; see "Encryption" in docs/storage-protocol.md.
 * Can be used by several threads at once.
 *
 * <p>New repository: {@link #create}, then store {@link #wrapWithPassphrase} and {@link #wrapWithRecoveryKey}
 * in repo.json. New device: {@link #unlockWithPassphrase} or {@link #unlockWithRecoveryKey}. After that, keep
 * {@link #masterKey} in the protected storage of the system, and pass it to the constructor at every start.
 */
public class Encryption {

    private static final int FORMAT_VERSION = 1;
    private static final int KEY_BYTES = 32;
    private static final int SALT_BYTES = 16;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BYTES = 16;
    private static final int CHUNK_ID_BYTES = 16;

    private static final int ARGON2_MEMORY_KIB = 64 * 1024;
    private static final int ARGON2_PASSES = 3;
    private static final int ARGON2_LANES = 4;
    /** Limits for settings read from the cloud, so that damaged ones cannot exhaust the device. */
    private static final int ARGON2_MAX_MEMORY_KIB = 1024 * 1024;
    private static final int ARGON2_MAX_PASSES = 100;
    private static final int ARGON2_MAX_LANES = 64;

    private static final String PASSPHRASE_WRAP = "repo.json#passphrase";
    private static final String RECOVERY_WRAP = "repo.json#recovery";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UUID repositoryId;
    private final byte[] masterKey;
    private final byte[] chunkKey;
    private final byte[] metadataKey;
    private final long[] gear = new long[256];

    /** Unlocks a repository with a master key that this device has stored. */
    public Encryption(UUID repositoryId, byte[] masterKey) {
        if (masterKey.length != KEY_BYTES) throw new IllegalArgumentException("The master key must have 32 bytes");
        this.repositoryId = repositoryId;
        this.masterKey = masterKey.clone();
        chunkKey = hkdf(masterKey, "chunks", KEY_BYTES);
        metadataKey = hkdf(masterKey, "metadata", KEY_BYTES);
        ByteBuffer.wrap(hkdf(masterKey, "gear", gear.length * Long.BYTES)).asLongBuffer().get(gear);
    }

    // ---- Master key ----

    /** Creates the random master key of a new repository. */
    public static Encryption create(UUID repositoryId) {
        return new Encryption(repositoryId, randomBytes(KEY_BYTES));
    }

    /** Slow on purpose, and needs 64 MiB of memory: do not call it on the UI thread. */
    public static Encryption unlockWithPassphrase(UUID repositoryId, WrappedMasterKey wrapped, String passphrase)
            throws EncryptionException {
        if (wrapped.lanes() < 1 || wrapped.lanes() > ARGON2_MAX_LANES
                || wrapped.passes() < 1 || wrapped.passes() > ARGON2_MAX_PASSES
                || wrapped.memoryKib() < 8 * wrapped.lanes() || wrapped.memoryKib() > ARGON2_MAX_MEMORY_KIB) {
            throw new EncryptionException("The key derivation settings are not valid");
        }
        byte[] key = argon2(passphrase, fromBase64(wrapped.salt()),
                wrapped.memoryKib(), wrapped.passes(), wrapped.lanes());
        return unwrap(repositoryId, key, PASSPHRASE_WRAP, wrapped.wrappedKey());
    }

    public static Encryption unlockWithRecoveryKey(UUID repositoryId, String wrappedKey, String recoveryKey)
            throws EncryptionException {
        byte[] key = RecoveryKey.parse(recoveryKey);
        if (key == null) throw new EncryptionException("The recovery key has a typing mistake");
        return unwrap(repositoryId, hkdf(key, "recovery", KEY_BYTES), RECOVERY_WRAP, wrappedKey);
    }

    /**
     * Encrypts the master key with a new passphrase. The old passphrase is not needed.
     * Slow on purpose, and needs 64 MiB of memory: do not call it on the UI thread.
     *
     * @throws IllegalArgumentException if the passphrase is not {@linkplain Passphrase#isStrong strong enough}.
     */
    public WrappedMasterKey wrapWithPassphrase(String passphrase) {
        if (!Passphrase.isStrong(passphrase)) throw new IllegalArgumentException("The passphrase is too weak");
        byte[] salt = randomBytes(SALT_BYTES);
        byte[] key = argon2(passphrase, salt, ARGON2_MEMORY_KIB, ARGON2_PASSES, ARGON2_LANES);
        String wrapped = toBase64(encrypt(key, repositoryId, PASSPHRASE_WRAP, masterKey));
        return new WrappedMasterKey(ARGON2_MEMORY_KIB, ARGON2_PASSES, ARGON2_LANES, toBase64(salt), wrapped);
    }

    /**
     * Encrypts the master key with a key from {@link RecoveryKey#generate}. Replacing the stored result
     * replaces the recovery key.
     *
     * @return the encrypted master key in Base64.
     */
    public String wrapWithRecoveryKey(String recoveryKey) {
        byte[] key = RecoveryKey.parse(recoveryKey);
        if (key == null) throw new IllegalArgumentException("The recovery key is not valid");
        return toBase64(encrypt(hkdf(key, "recovery", KEY_BYTES), repositoryId, RECOVERY_WRAP, masterKey));
    }

    /** The unprotected master key. Store it only encrypted by the system (DPAPI, Android Keystore). */
    public byte[] masterKey() {
        return masterKey.clone();
    }

    // ---- Files ----

    /**
     * Splits a file into chunks, and encrypts and passes on each one that is not in the cloud yet.
     * Only about three chunks (24 MiB) are in memory at a time. Does not close the stream.
     */
    public FileContents encryptFile(InputStream in, ChunkTarget target) throws IOException {
        Chunker chunker = new Chunker(in, gear);
        MessageDigest fileHash = newSha256();
        List<Chunk> chunks = new ArrayList<>();
        Map<String, Chunk> ownChunks = new HashMap<>();
        long size = 0;
        for (byte[] contents = chunker.next(); contents != null; contents = chunker.next()) {
            fileHash.update(contents);
            size += contents.length;

            String hash = toHex(sha256(contents));
            Chunk chunk = ownChunks.get(hash);
            if (chunk == null) chunk = target.findExisting(contents.length, hash);
            if (chunk == null) {
                chunk = new Chunk(toHex(randomBytes(CHUNK_ID_BYTES)), contents.length, hash);
                target.upload(chunk.objectKey(), encrypt(chunkKey, repositoryId, chunk.objectKey(), contents));
            }
            ownChunks.put(hash, chunk);
            chunks.add(chunk);
        }
        return new FileContents(size, toHex(fileHash.digest()), chunks);
    }

    /**
     * Puts a file together from its chunks and verifies it. Does not close the stream.
     *
     * <p>Write to a temporary file, and use it only if this method returns normally: when a later chunk
     * is damaged, the ones before it have already been written.
     */
    public void decryptFile(FileContents file, ChunkSource source, OutputStream out)
            throws IOException, EncryptionException {
        MessageDigest fileHash = newSha256();
        long size = 0;
        for (Chunk chunk : file.chunks()) {
            byte[] contents = source.readLocal(chunk);
            if (contents == null || !matches(chunk, contents)) {
                String key = chunk.objectKey();
                contents = decrypt(chunkKey, repositoryId, key, source.download(key));
                if (!matches(chunk, contents)) {
                    throw new EncryptionException("Chunk " + chunk.id() + " does not have the expected contents");
                }
            }
            fileHash.update(contents);
            size += contents.length;
            out.write(contents);
        }
        if (size != file.size() || !toHex(fileHash.digest()).equals(file.hash())) {
            throw new EncryptionException("The file does not have the expected contents");
        }
    }

    private static boolean matches(Chunk chunk, byte[] contents) {
        return contents.length == chunk.size() && toHex(sha256(contents)).equals(chunk.hash());
    }

    // ---- Metadata: logs, heads, checkpoints, sets, device and shared settings ----

    /** @param objectKey where the object is stored; it can be decrypted only with the same key. */
    public byte[] encryptMetadata(String objectKey, byte[] contents) {
        return encrypt(metadataKey, repositoryId, objectKey, contents);
    }

    public byte[] decryptMetadata(String objectKey, byte[] encrypted) throws EncryptionException {
        return decrypt(metadataKey, repositoryId, objectKey, encrypted);
    }

    // ---- Primitives ----

    private static Encryption unwrap(UUID repositoryId, byte[] key, String objectKey, String wrapped)
            throws EncryptionException {
        byte[] masterKey = decrypt(key, repositoryId, objectKey, fromBase64(wrapped));
        if (masterKey.length != KEY_BYTES) throw new EncryptionException("The master key is not valid");
        return new Encryption(repositoryId, masterKey);
    }

    /** @return nonce, encrypted contents and authentication tag. */
    private static byte[] encrypt(byte[] key, UUID repositoryId, String objectKey, byte[] contents) {
        byte[] nonce = randomBytes(NONCE_BYTES);
        byte[] result = Arrays.copyOf(nonce, NONCE_BYTES + contents.length + TAG_BYTES);
        try {
            cipher(Cipher.ENCRYPT_MODE, key, nonce, repositoryId, objectKey)
                    .doFinal(contents, 0, contents.length, result, NONCE_BYTES);
            return result;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM is not available", e);
        }
    }

    private static byte[] decrypt(byte[] key, UUID repositoryId, String objectKey, byte[] encrypted)
            throws EncryptionException {
        if (encrypted.length < NONCE_BYTES + TAG_BYTES) throw new EncryptionException("The data is incomplete");
        byte[] nonce = Arrays.copyOf(encrypted, NONCE_BYTES);
        try {
            return cipher(Cipher.DECRYPT_MODE, key, nonce, repositoryId, objectKey)
                    .doFinal(encrypted, NONCE_BYTES, encrypted.length - NONCE_BYTES);
        } catch (AEADBadTagException e) {
            throw new EncryptionException("The passphrase or key is wrong, or the data is damaged", e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM is not available", e);
        }
    }

    private static Cipher cipher(int mode, byte[] key, byte[] nonce, UUID repositoryId, String objectKey)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BYTES * 8, nonce));
        cipher.updateAAD(utf8(FORMAT_VERSION + "\n" + repositoryId + "\n" + objectKey));
        return cipher;
    }

    private static byte[] argon2(String passphrase, byte[] salt, int memoryKib, int passes, int lanes) {
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(memoryKib)
                .withIterations(passes)
                .withParallelism(lanes)
                .withSalt(salt)
                .build());
        byte[] key = new byte[KEY_BYTES];
        generator.generateBytes(utf8(Passphrase.normalize(passphrase)), key);
        return key;
    }

    private static byte[] hkdf(byte[] key, String label, int length) {
        HKDFBytesGenerator generator = new HKDFBytesGenerator(new SHA256Digest());
        generator.init(new HKDFParameters(key, null, utf8(label)));
        byte[] result = new byte[length];
        generator.generateBytes(result, 0, length);
        return result;
    }

    static byte[] sha256(byte[] data) {
        return newSha256().digest(data);
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static byte[] randomBytes(int count) {
        byte[] bytes = new byte[count];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String toBase64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] fromBase64(String text) throws EncryptionException {
        try {
            return Base64.getDecoder().decode(text);
        } catch (IllegalArgumentException e) {
            throw new EncryptionException("The data is not valid Base64", e);
        }
    }

    /** HexFormat needs a newer Android than the rest of this class. */
    private static String toHex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            text.append(Character.forDigit(b >> 4 & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return text.toString();
    }
}
