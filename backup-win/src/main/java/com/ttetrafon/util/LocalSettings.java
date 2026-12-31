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
import java.util.stream.Stream;

/**
 * Settings stored in {user}\AppData\Local\system-intelligence\Backup\, read
 * once at startup
 * and written on every change. A missing settings file is normal; the
 * application then starts with no settings.
 * If saving fails the settings stay in memory and {@link #saveProblem()} says
 * why.
 */
public class LocalSettings {
    public static LocalSettings instance;

    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create();

    private JsonObject settings = new JsonObject();
    private final Path directory;
    /**
     * Set when there is a settings file that could not be understood; it must be
     * renamed before saving.
     */
    private boolean keepExistingFile;
    private String saveProblem;
    private Runnable saveProblemListener = () -> {
    };

    private LocalSettings() {
        Path path = FileHandler.localAppDataDirectory().resolve("system-intelligence").resolve("Backup");
        Optional<String> failure = FileHandler.createDirectory(path);
        if (failure.isPresent()) {
            directory = null;
            saveProblem = describeProblem(path, failure.get());
        } else {
            directory = path;
            read(directory.resolve(Constants.CONFIG_FILE));
        }
    }

    public static void initialise() {
        if (instance == null)
            instance = new LocalSettings();
    }

    /** A copy of the stored value for the top-level key, if there is one. */
    public Optional<JsonElement> get(String key) {
        return Optional.ofNullable(settings.get(key)).map(JsonElement::deepCopy);
    }

    /** Stores the value under the top-level key and saves the settings file. */
    public void set(String key, JsonElement value) {
        settings.add(key, value.deepCopy());
        if (directory != null)
            save(directory.resolve(Constants.CONFIG_FILE));
    }

    /**
     * Why the settings are not being saved, or empty if there is no known problem.
     */
    public Optional<String> saveProblem() {
        return Optional.ofNullable(saveProblem);
    }

    /**
     * Replaces the listener that is told when {@link #saveProblem()} may have
     * changed.
     */
    public void onSaveProblemChange(Runnable listener) {
        saveProblemListener = listener;
    }

    /** The settings directory, or empty if it could not be created. */
    public Optional<Path> directory() {
        return Optional.ofNullable(directory);
    }

    private void read(Path file) {
        String contents = FileHandler.readFile(file);
        if (contents == null) {
            keepExistingFile = FileHandler.exists(file);
            return;
        }

        try {
            JsonElement parsed = GSON.fromJson(contents, JsonElement.class);
            if (parsed == null || !parsed.isJsonObject()) {
                Logger.warn("Ignoring settings file '" + file + "': it does not hold a JSON object");
                keepExistingFile = true;
                return;
            }
            settings = parsed.getAsJsonObject();
            keepExistingFile = Stream
                    .of(Constants.PERIODIC_BACKUP_SETS_KEY, Constants.LIVE_WATCH_SETS_KEY, Constants.LOGGER_KEY,
                            Constants.ENCRYPTION_KEY)
                    .map(settings::get)
                    .anyMatch(value -> value != null && !value.isJsonObject());
        } catch (JsonParseException e) {
            Logger.error("Failed to parse settings file '" + file + "': " + e.getMessage());
            keepExistingFile = true;
        }
    }

    private void save(Path file) {
        Optional<String> failure = Optional.empty();
        if (keepExistingFile) {
            failure = FileHandler.renameToBackup(file);
            keepExistingFile = failure.isPresent();
        }
        if (failure.isEmpty())
            failure = FileHandler.writeFile(file, GSON.toJson(settings));

        saveProblem = failure.map(reason -> describeProblem(file, reason)).orElse(null);
        saveProblemListener.run();
    }

    private static String describeProblem(Path path, String reason) {
        return "Settings cannot be saved to " + path + " (" + reason + "). Changes will be lost on exit.";
    }
}
