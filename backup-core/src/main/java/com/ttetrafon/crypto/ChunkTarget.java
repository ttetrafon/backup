package com.ttetrafon.crypto;

import java.io.IOException;

/** Receives the chunks of a file while it is encrypted. */
@FunctionalInterface
public interface ChunkTarget {

    void upload(String objectKey, byte[] encrypted) throws IOException;

    /**
     * Looks for a chunk with these contents that is already in the cloud and may be reused. It is then not uploaded.
     *
     * @return the chunk, or null to upload a new one.
     */
    default Chunk findExisting(int size, String hash) {
        return null;
    }
}
