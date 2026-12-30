package com.ttetrafon.window;

import com.ttetrafon.backup.BackupSets;

public class PeriodicBackupPanel extends SetsPanel {

    public PeriodicBackupPanel() {
        super(BackupSets.PERIODIC, PeriodicBackupSet::new);
    }
}
