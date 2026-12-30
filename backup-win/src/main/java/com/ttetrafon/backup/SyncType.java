package com.ttetrafon.backup;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** In which direction the files of a set are copied. */
public enum SyncType {
    TWO_WAY("Two-way"),
    UPLOAD("Upload"),
    DOWNLOAD("Download");

    private final String label;

    SyncType(String label) {
        this.label = label;
    }

    /**
     * The text that stands for this type in the settings, for example "two-way".
     */
    String key() {
        return label.toLowerCase(Locale.ROOT);
    }

    static Optional<SyncType> fromKey(String key) {
        return Stream.of(values()).filter(type -> type.key().equals(key)).findFirst();
    }

    /** The name as shown to the user. */
    @Override
    public String toString() {
        return label;
    }
}
