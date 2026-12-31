package com.ttetrafon.util;

import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.Win32Exception;

import java.util.Optional;

/** Windows data protection: only the same Windows user on the same computer can read what it protects. */
public class Dpapi {

    /** @throws Win32Exception if Windows refuses. */
    public static byte[] protect(byte[] data) {
        return Crypt32Util.cryptProtectData(data);
    }

    /** @return empty if the data is damaged, or was protected by another user or on another computer. */
    public static Optional<byte[]> unprotect(byte[] data) {
        try {
            return Optional.of(Crypt32Util.cryptUnprotectData(data));
        } catch (Win32Exception e) {
            Logger.warn("Windows could not read protected data: " + e.getMessage());
            return Optional.empty();
        }
    }
}
