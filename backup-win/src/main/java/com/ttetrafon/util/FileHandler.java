package com.ttetrafon.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** All file and directory access. Failures are reported through return values instead of exceptions. */
public class FileHandler {

    /** @return the text as a path, or null if it is not a valid one. */
    public static Path toPath(String text) {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    public static boolean isDirectory(Path path) {
        return Files.isDirectory(path);
    }

    /** @return %LOCALAPPDATA%, or {user.home}\AppData\Local if the variable is unset or invalid. */
    public static Path localAppDataDirectory() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path path = localAppData == null || localAppData.isBlank() ? null : toPath(localAppData);
        return path != null ? path : Path.of(System.getProperty("user.home"), "AppData", "Local");
    }

    /**
     * Creates the directory and any missing parents; an existing directory is fine.
     *
     * @return true if the directory exists afterwards, false otherwise.
     */
    public static boolean createDirectory(Path path) {
        try {
            Files.createDirectories(path);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("Failed to create directory '" + path + "': " + e);
            return false;
        }
    }

    /**
     * Reads the whole file as UTF-8 text.
     *
     * @return the file contents, or null if the file does not exist or cannot be read.
     */
    public static String readFile(Path path) {
        try {
            if (!Files.isRegularFile(path)) {
                return null;
            }
            return Files.readString(path, StandardCharsets.UTF_8);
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
    public static boolean writeFile(Path path, String contents) {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null && !createDirectory(parent)) {
            return false;
        }
        try {
            Files.writeString(path, contents == null ? "" : contents, StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("Failed to write file '" + path + "': " + e.getMessage());
            return false;
        }
    }
}
