package com.ttetrafon.crypto;

/**
 * The master key encrypted with a passphrase, and the Argon2id settings needed to unwrap it. Stored in repo.json.
 *
 * @param salt       Base64
 * @param wrappedKey Base64
 */
public record WrappedMasterKey(int memoryKib, int passes, int lanes, String salt, String wrappedKey) {
}
