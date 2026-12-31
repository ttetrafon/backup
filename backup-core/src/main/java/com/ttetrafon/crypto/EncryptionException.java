package com.ttetrafon.crypto;

/** Data could not be decrypted: the passphrase or key is wrong, or the data is damaged or was tampered with. */
public class EncryptionException extends Exception {

    public EncryptionException(String message) {
        super(message);
    }

    public EncryptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
