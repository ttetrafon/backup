package com.ttetrafon.crypto;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/** Splits a stream into content-defined chunks; see "Chunking" in docs/storage-protocol.md. */
class Chunker {

    static final int MIN_SIZE = 1 << 20;
    static final int TARGET_SIZE = 4 << 20;
    static final int MAX_SIZE = 8 << 20;

    private final InputStream in;
    private final long[] gear;
    private final byte[] buffer = new byte[MAX_SIZE];
    private int buffered;

    Chunker(InputStream in, long[] gear) {
        this.in = in;
        this.gear = gear;
    }

    /** @return the next chunk, or null at the end of the stream. */
    byte[] next() throws IOException {
        while (buffered < MAX_SIZE) {
            int read = in.read(buffer, buffered, MAX_SIZE - buffered);
            if (read < 0) break;
            buffered += read;
        }
        if (buffered == 0) return null;

        int size = chunkSize();
        byte[] chunk = Arrays.copyOf(buffer, size);
        buffered -= size;
        System.arraycopy(buffer, size, buffer, 0, buffered);
        return chunk;
    }

    private int chunkSize() {
        long hash = 0;
        for (int i = MIN_SIZE; i < buffered; i++) {
            hash = (hash << 1) + gear[buffer[i] & 0xFF];
            int size = i + 1;
            // The highest 24 bits have to be zero, or only the highest 20 beyond the target size.
            if (hash >>> (size > TARGET_SIZE ? 44 : 40) == 0) return size;
        }
        return buffered;
    }
}
