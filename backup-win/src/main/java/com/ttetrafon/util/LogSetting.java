package com.ttetrafon.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.ttetrafon.Constants;

/**
 * The limits of the {@link Logger}, stored in the settings under
 * {@link Constants#LOGGER_KEY}.
 */
public enum LogSetting {
    MAX_FILES("max-files", 100),
    MAX_FILE_SIZE_MB("max-file-size-mb", 20),
    /** How many of the latest messages are kept in memory for the window. */
    MAX_MESSAGES("max-messages", 200);

    public static final int MIN = 1;
    public static final int MAX = 9999;

    private final String key;
    private final int defaultValue;
    private volatile int value;

    LogSetting(String key, int defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    /**
     * Reads all the values from the settings; those that are missing or not valid
     * get their default.
     */
    public static void load() {
        JsonObject stored = read();
        for (LogSetting setting : values())
            setting.value = setting.parse(stored.get(setting.key));
    }

    public int get() {
        return value;
    }

    /** Applies the value to the logger at once and saves it. */
    public void set(int newValue) {
        value = newValue;
        Logger.applySettings();

        JsonObject stored = read();
        stored.addProperty(key, newValue);
        LocalSettings.instance.set(Constants.LOGGER_KEY, stored);
    }

    private int parse(JsonElement stored) {
        if (stored == null)
            return defaultValue;
        try {
            int parsed = stored.getAsBigDecimal().intValueExact();
            if (parsed >= MIN && parsed <= MAX)
                return parsed;
        } catch (RuntimeException e) {
            // not a whole number; reported below
        }
        Logger.warn("Ignoring logger setting '" + key + "': " + stored + " is not a whole number from "
                + MIN + " to " + MAX + "; using " + defaultValue);
        return defaultValue;
    }

    private static JsonObject read() {
        return LocalSettings.instance.get(Constants.LOGGER_KEY)
                .filter(JsonElement::isJsonObject)
                .map(JsonElement::getAsJsonObject)
                .orElseGet(JsonObject::new);
    }
}
