package com.ttetrafon.window;

import com.ttetrafon.backup.BackupSets;

/** A backup set that also has timings. */
public class PeriodicBackupSet extends BackupSet {

    public PeriodicBackupSet(BackupSets sets, BackupSets.Entry entry, Runnable onRemove) {
        super(sets, entry, onRemove);
        addSection(new TimingPanel(sets.timings(entry.id()), timings -> sets.setTimings(entry.id(), timings)));
    }
}
