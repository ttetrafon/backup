package com.ttetrafon.backup;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.ttetrafon.Constants;
import com.ttetrafon.crypto.Encryption;
import com.ttetrafon.crypto.EncryptionException;
import com.ttetrafon.crypto.RecoveryKey;
import com.ttetrafon.crypto.WrappedMasterKey;
import com.ttetrafon.util.Dpapi;
import com.ttetrafon.util.LocalSettings;
import com.ttetrafon.util.Logger;

import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * The encryption of this computer, stored in the settings under
 * {@link Constants#ENCRYPTION_KEY}.
 *
 * <p>
 * Changes take two steps, because deriving a key from a passphrase is slow: a
 * {@code prepare} method, which
 * may run on any thread, and then {@link #save} on the event dispatch thread.
 */
public class EncryptionSettings {

    // TODO: Upload the repository ID and the wrapped master keys as repo.json once
    // there is a cloud provider, and
    // let other computers join with them. See docs/storage-protocol.md.

    public static final EncryptionSettings INSTANCE = new EncryptionSettings();

    public enum State {
        NOT_SET_UP,
        /** Ready to encrypt and decrypt. */
        UNLOCKED,
        /**
         * Windows cannot read the master key, so the passphrase or the recovery key is
         * needed.
         */
        LOCKED,
        /**
         * The settings are there but cannot be understood. They are left alone, since
         * they may hold the only key.
         */
        DAMAGED
    }

    /**
     * What is written to the settings file. The passphrase and the recovery key
     * themselves are never stored.
     */
    private record Stored(UUID repositoryId, String protectedMasterKey,
            WrappedMasterKey passphraseWrap, String recoveryWrap) {

        boolean isComplete() {
            return repositoryId != null && recoveryWrap != null && passphraseWrap != null
                    && passphraseWrap.salt() != null && passphraseWrap.wrappedKey() != null;
        }
    }

    /** A change that has not been saved yet. */
    public static class Change {
        private final Stored stored;
        private final Encryption encryption;
        private final String recoveryKey;

        private Change(Stored stored, Encryption encryption, String recoveryKey) {
            this.stored = stored;
            this.encryption = encryption;
            this.recoveryKey = recoveryKey;
        }

        /**
         * The new recovery key, to be shown to the user once; empty if this change does
         * not make one.
         */
        public Optional<String> recoveryKey() {
            return Optional.ofNullable(recoveryKey);
        }
    }

    private static final Gson GSON = new GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_DASHES).create();

    private volatile State state;
    private volatile Stored stored;
    private volatile Encryption encryption;

    EncryptionSettings() {
        Optional<JsonElement> settings = LocalSettings.instance.get(Constants.ENCRYPTION_KEY);
        if (settings.isEmpty()) {
            state = State.NOT_SET_UP;
            return;
        }
        stored = parse(settings.get());
        if (stored == null) {
            Logger.error("The encryption settings are damaged; they are left as they are");
            state = State.DAMAGED;
            return;
        }
        encryption = readMasterKey(stored);
        state = encryption == null ? State.LOCKED : State.UNLOCKED;
    }

    public State state() {
        return state;
    }

    /** Empty unless the state is {@link State#UNLOCKED}. */
    public Optional<Encryption> encryption() {
        return Optional.ofNullable(encryption);
    }

    /** Creates a master key, and a recovery key to show to the user. Slow. */
    public Change prepareSetUp(String passphrase) {
        require(State.NOT_SET_UP);
        UUID repositoryId = UUID.randomUUID();
        Encryption created = Encryption.create(repositoryId);
        String recoveryKey = RecoveryKey.generate();
        return new Change(new Stored(repositoryId, protect(created), created.wrapWithPassphrase(passphrase),
                created.wrapWithRecoveryKey(recoveryKey)), created, recoveryKey);
    }

    /**
     * Slow.
     *
     * @param secret the passphrase or the recovery key.
     * @throws EncryptionException if it is neither.
     */
    public Change prepareUnlock(String secret) throws EncryptionException {
        require(State.LOCKED);
        Encryption unlocked = RecoveryKey.isValid(secret)
                ? Encryption.unlockWithRecoveryKey(stored.repositoryId(), stored.recoveryWrap(), secret)
                : Encryption.unlockWithPassphrase(stored.repositoryId(), stored.passphraseWrap(), secret);
        return new Change(new Stored(stored.repositoryId(), protect(unlocked), stored.passphraseWrap(),
                stored.recoveryWrap()), unlocked, null);
    }

    /** Slow. The old passphrase stops working once this is saved. */
    public Change preparePassphrase(String passphrase) {
        require(State.UNLOCKED);
        return new Change(new Stored(stored.repositoryId(), stored.protectedMasterKey(),
                encryption.wrapWithPassphrase(passphrase), stored.recoveryWrap()), encryption, null);
    }

    /** The old recovery key stops working once this is saved. */
    public Change prepareRecoveryKey() {
        require(State.UNLOCKED);
        String recoveryKey = RecoveryKey.generate();
        return new Change(new Stored(stored.repositoryId(), stored.protectedMasterKey(), stored.passphraseWrap(),
                encryption.wrapWithRecoveryKey(recoveryKey)), encryption, recoveryKey);
    }

    /** Applies the change and writes it to the settings. */
    public void save(Change change) {
        stored = change.stored;
        encryption = change.encryption;
        state = State.UNLOCKED;
        LocalSettings.instance.set(Constants.ENCRYPTION_KEY, GSON.toJsonTree(stored));
    }

    private void require(State expected) {
        if (state != expected)
            throw new IllegalStateException("The encryption is " + state + ", not " + expected);
    }

    /** @return null if the settings are not complete. */
    private static Stored parse(JsonElement settings) {
        try {
            Stored parsed = GSON.fromJson(settings, Stored.class);
            return parsed != null && parsed.isComplete() ? parsed : null;
        } catch (JsonParseException e) {
            return null; // the message could quote the settings, so it is not logged
        }
    }

    private static String protect(Encryption encryption) {
        return Base64.getEncoder().encodeToString(Dpapi.protect(encryption.masterKey()));
    }

    /**
     * @return null if the master key cannot be read by this Windows user on this
     *         computer.
     */
    private static Encryption readMasterKey(Stored stored) {
        if (stored.protectedMasterKey() == null)
            return null;
        try {
            return Dpapi.unprotect(Base64.getDecoder().decode(stored.protectedMasterKey()))
                    .map(key -> new Encryption(stored.repositoryId(), key))
                    .orElse(null);
        } catch (IllegalArgumentException e) {
            Logger.warn("The stored master key is not valid");
            return null;
        }
    }
}
