package com.ttetrafon.crypto;

import java.io.IOException;

/** Supplies the chunks of a file while it is decrypted. */
@FunctionalInterface
public interface ChunkSource {

    byte[] download(String objectKey) throws IOException;

    /**
     * Reads the unencrypted contents of a chunk from a file on this device. They are verified,
     * and the chunk is downloaded if they do not match.
     *
     * @return the contents, or null to download the chunk.
     */
    default byte[] readLocal(Chunk chunk) throws IOException {
        return null;
    }
}
