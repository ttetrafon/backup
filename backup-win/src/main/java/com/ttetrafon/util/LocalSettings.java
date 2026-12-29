package com.ttetrafon.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.ttetrafon.Constants;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Settings stored in {user}\AppData\Local\system-intelligence\Backup\, read once at startup.
 * A missing settings file is normal; the application then starts with no settings.
 */
public class LocalSettings {
    public static LocalSettings instance;

    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    private JsonObject settings = new JsonObject();
    private final Path directory;

    private LocalSettings() {
        directory = createDirectory();
        if (directory != null) read(directory.resolve(Constants.CONFIG_FILE));
    }

    public static void initialise() {
        if (instance == null) instance = new LocalSettings();
    }

    /** A copy of the stored value for the top-level key, if there is one. */
    public Optional<JsonElement> get(String key) {
        return Optional.ofNullable(settings.get(key)).map(JsonElement::deepCopy);
    }

    /** The settings directory, or empty if it could not be created. */
    public Optional<Path> directory() {
        return Optional.ofNullable(directory);
    }

    private static Path createDirectory() {
        Path path = FileHandler.localAppDataDirectory().resolve("system-intelligence").resolve("Backup");
        return FileHandler.createDirectory(path) ? path : null;
    }

    private void read(Path file) {
        String contents = FileHandler.readFile(file);
        if (contents == null) return;

        try {
            JsonElement parsed = GSON.fromJson(contents, JsonElement.class);
            if (parsed == null || !parsed.isJsonObject()) {
                System.err.println("Ignoring settings file '" + file + "': it does not hold a JSON object");
                return;
            }
            settings = parsed.getAsJsonObject();
        } catch (JsonParseException e) {
            System.err.println("Failed to parse settings file '" + file + "': " + e.getMessage());
        }
    }
}
