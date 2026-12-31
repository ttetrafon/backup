package com.ttetrafon.backup;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.ttetrafon.Constants;
import com.ttetrafon.backup.EncryptionSettings.Change;
import com.ttetrafon.backup.EncryptionSettings.State;
import com.ttetrafon.crypto.EncryptionException;
import com.ttetrafon.crypto.Passphrase;
import com.ttetrafon.util.LocalSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class EncryptionSettingsTest {

    @BeforeAll
    static void useTestSettings() {
        // build.gradle sets the variable. Without it, the test would overwrite the settings of the user.
        assertNotEquals(Path.of(System.getProperty("user.home"), "AppData", "Local"),
                Path.of(System.getenv("LOCALAPPDATA")), "Run this test with Gradle");
        LocalSettings.initialise();
    }

    /** One test for the whole life of the settings, since they are shared by the process. */
    @Test
    void setUpChangeLockAndUnlock() throws Exception {
        String first = Passphrase.generate();
        String second = Passphrase.generate();

        EncryptionSettings settings = new EncryptionSettings();
        assertEquals(State.NOT_SET_UP, settings.state());
        assertTrue(settings.encryption().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> settings.prepareSetUp("password"));

        Change setUp = settings.prepareSetUp(first);
        assertEquals(State.NOT_SET_UP, settings.state(), "nothing changes before saving");
        settings.save(setUp);
        String firstRecoveryKey = setUp.recoveryKey().orElseThrow();
        byte[] masterKey = masterKey(settings);

        // The next start needs no passphrase, and no secret is in the file.
        EncryptionSettings restarted = new EncryptionSettings();
        assertEquals(State.UNLOCKED, restarted.state());
        assertArrayEquals(masterKey, masterKey(restarted));
        String file = Files.readString(LocalSettings.instance.directory().orElseThrow().resolve(Constants.CONFIG_FILE));
        assertFalse(file.contains(first) || file.contains(firstRecoveryKey)
                || file.contains(java.util.Base64.getEncoder().encodeToString(masterKey)));

        restarted.save(restarted.preparePassphrase(second));
        Change replaced = restarted.prepareRecoveryKey();
        restarted.save(replaced);

        // Only the latest secrets unlock settings that Windows cannot read.
        for (String secret : new String[]{second, replaced.recoveryKey().orElseThrow()}) {
            JsonObject stored = stored();
            stored.addProperty("protected-master-key", "AAAA");
            LocalSettings.instance.set(Constants.ENCRYPTION_KEY, stored);

            EncryptionSettings locked = new EncryptionSettings();
            assertEquals(State.LOCKED, locked.state());
            assertThrows(EncryptionException.class, () -> locked.prepareUnlock(first));
            assertThrows(EncryptionException.class, () -> locked.prepareUnlock(firstRecoveryKey));
            locked.save(locked.prepareUnlock(secret));
            assertArrayEquals(masterKey, masterKey(locked));
            assertEquals(State.UNLOCKED, new EncryptionSettings().state());
        }

        JsonObject incomplete = stored();
        incomplete.remove("passphrase-wrap");
        LocalSettings.instance.set(Constants.ENCRYPTION_KEY, incomplete);
        EncryptionSettings damaged = new EncryptionSettings();
        assertEquals(State.DAMAGED, damaged.state());
        assertThrows(IllegalStateException.class, () -> damaged.prepareSetUp(first));

        LocalSettings.instance.set(Constants.ENCRYPTION_KEY, new JsonPrimitive("text"));
        assertEquals(State.DAMAGED, new EncryptionSettings().state());
    }

    private static byte[] masterKey(EncryptionSettings settings) {
        return settings.encryption().orElseThrow().masterKey();
    }

    private static JsonObject stored() {
        return LocalSettings.instance.get(Constants.ENCRYPTION_KEY).orElseThrow().getAsJsonObject();
    }
}
