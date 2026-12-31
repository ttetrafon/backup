package com.ttetrafon.crypto;

/**
 * One encrypted piece of a file, as listed in its entry.
 *
 * @param id   random, 32 hexadecimal digits
 * @param size size of the contents before encryption
 * @param hash SHA-256 of the contents before encryption, in lower case hexadecimal
 */
public record Chunk(String id, int size, String hash) {

    /** The key of the object that holds this chunk in the bucket. */
    public String objectKey() {
        return "objects/" + id.substring(0, 2) + "/" + id;
    }
}
