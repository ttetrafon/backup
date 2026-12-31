package com.ttetrafon.crypto;

import com.nulabinc.zxcvbn.Zxcvbn;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** Generates passphrases and checks the strength of those chosen by the user. */
public class Passphrase {

    private static final int WORDS = 6;
    private static final int WORD_LIST_SIZE = 7776;
    /** Passphrases that an attacker is expected to find in fewer than 10^14 guesses are too weak. */
    private static final double MIN_GUESSES_LOG10 = 14;
    /** The strength check gets slow for long texts. */
    private static final int MAX_CHECKED_LENGTH = 100;

    private Passphrase() {
    }

    /** @return six random words separated by spaces, about 77 bits. */
    public static String generate() {
        List<String> words = readWords();
        SecureRandom random = new SecureRandom();
        List<String> chosen = new ArrayList<>();
        for (int i = 0; i < WORDS; i++) {
            chosen.add(words.get(random.nextInt(words.size())));
        }
        return String.join(" ", chosen);
    }

    /** Whether the passphrase is strong enough to protect a repository against guessing offline. */
    public static boolean isStrong(String passphrase) {
        return guessesLog10(passphrase) >= MIN_GUESSES_LOG10;
    }

    /** @return the strength from 0 to 100, for a strength meter; 100 is what {@link #isStrong} requires. */
    public static int strengthPercent(String passphrase) {
        return (int) Math.min(100, 100 * guessesLog10(passphrase) / MIN_GUESSES_LOG10);
    }

    private static double guessesLog10(String passphrase) {
        String text = normalize(passphrase);
        if (text.isEmpty()) return 0;
        String checked = text.substring(0, Math.min(text.length(), MAX_CHECKED_LENGTH));
        return Math.max(0, new Zxcvbn().measure(checked).getGuessesLog10());
    }

    /** Makes the same passphrase give the same text on every keyboard: Unicode NFC, without spaces around it. */
    static String normalize(String passphrase) {
        return Normalizer.normalize(passphrase, Normalizer.Form.NFC).trim();
    }

    static List<String> readWords() {
        List<String> words = new ArrayList<>();
        try (InputStream in = Passphrase.class.getResourceAsStream("wordlist.txt")) {
            if (in == null) throw new IllegalStateException("The word list is missing");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.isEmpty() && !line.startsWith("#")) words.add(line);
            }
        } catch (IOException e) {
            throw new IllegalStateException("The word list cannot be read", e);
        }
        if (words.size() != WORD_LIST_SIZE) throw new IllegalStateException("The word list is incomplete");
        return words;
    }
}
