package com.ttetrafon.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class FileHandler {

    /**
     * Reads the whole file as UTF-8 text.
     *
     * @return the file contents, or null if the file does not exist or cannot be read.
     */
    public static String readFile(String path) {
        try {
            Path p = Paths.get(path);
            if (!Files.isRegularFile(p)) {
                return null;
            }
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            System.err.println("Failed to read file '" + path + "': " + e.getMessage());
            return null;
        }
    }

    /**
     * Writes the contents to the file as UTF-8 text, creating missing parent directories
     * and replacing any existing content.
     *
     * @return true if the file was written, false otherwise.
     */
    public static boolean writeFile(String path, String contents) {
        try {
            Path p = Paths.get(path);
            Path parent = p.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(p, contents == null ? "" : contents, StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("Failed to write file '" + path + "': " + e.getMessage());
            return false;
        }
    }
}
