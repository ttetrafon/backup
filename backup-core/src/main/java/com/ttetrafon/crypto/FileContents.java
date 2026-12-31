package com.ttetrafon.crypto;

import java.util.List;

/**
 * What an entry stores about the contents of a file, and all that is needed to decrypt it.
 *
 * @param size   size of the file
 * @param hash   SHA-256 of the file, in lower case hexadecimal
 * @param chunks the chunks in order; none for an empty file
 */
public record FileContents(long size, String hash, List<Chunk> chunks) {
}
