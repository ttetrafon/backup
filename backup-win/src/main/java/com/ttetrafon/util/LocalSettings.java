package com.ttetrafon.util;

public class LocalSettings {
    public static LocalSettings instance;

    private LocalSettings() {
        // Read configuration file

        // Read current settings

    }

    public static void initialise() {
        if (instance == null) instance = new LocalSettings();
    }
}
