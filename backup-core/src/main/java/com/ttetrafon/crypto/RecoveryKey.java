package com.ttetrafon.crypto;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

/**
 * The backup code that unlocks a repository when the passphrase is lost: 256 random bits and a 24-bit checksum,
 * written as 14 groups of 4 characters. It uses Crockford's Base32, which has no I, L, O or U.
 */
public class RecoveryKey {

    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final int KEY_BYTES = 32;
    private static final int CHECKSUM_BYTES = 3;
    private static final int CHARACTERS = (KEY_BYTES + CHECKSUM_BYTES) * 8 / 5;
    private static final int GROUP_SIZE = 4;

    private RecoveryKey() {
    }

    public static String generate() {
        byte[] key = new byte[KEY_BYTES];
        new SecureRandom().nextBytes(key);
        return format(key);
    }

    /** Whether the text is a complete recovery key without typing mistakes. It may still be for another repository. */
    public static boolean isValid(String text) {
        return parse(text) != null;
    }

    static String format(byte[] key) {
        byte[] data = Arrays.copyOf(key, KEY_BYTES + CHECKSUM_BYTES);
        System.arraycopy(Encryption.sha256(key), 0, data, KEY_BYTES, CHECKSUM_BYTES);

        StringBuilder text = new StringBuilder();
        for (int i = 0; i < CHARACTERS; i++) {
            if (i > 0 && i % GROUP_SIZE == 0) text.append('-');
            int value = 0;
            for (int bit = i * 5; bit < i * 5 + 5; bit++) {
                value = value << 1 | data[bit / 8] >> 7 - bit % 8 & 1;
            }
            text.append(ALPHABET.charAt(value));
        }
        return text.toString();
    }

    /** Accepts any case, spaces and dashes, and the letters that look like 0 and 1. @return null if it is not valid. */
    static byte[] parse(String text) {
        String characters = text.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "")
                .replace('O', '0').replace('I', '1').replace('L', '1');
        if (characters.length() != CHARACTERS) return null;

        byte[] data = new byte[KEY_BYTES + CHECKSUM_BYTES];
        for (int i = 0; i < CHARACTERS; i++) {
            int value = ALPHABET.indexOf(characters.charAt(i));
            if (value < 0) return null;
            for (int j = 0; j < 5; j++) {
                int bit = i * 5 + j;
                data[bit / 8] |= (byte) ((value >> 4 - j & 1) << 7 - bit % 8);
            }
        }
        byte[] key = Arrays.copyOf(data, KEY_BYTES);
        byte[] checksum = Arrays.copyOf(Encryption.sha256(key), CHECKSUM_BYTES);
        return Arrays.equals(checksum, Arrays.copyOfRange(data, KEY_BYTES, data.length)) ? key : null;
    }
}
