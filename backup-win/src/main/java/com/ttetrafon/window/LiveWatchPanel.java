package com.ttetrafon.window;

import com.ttetrafon.backup.BackupSets;

public class LiveWatchPanel extends SetsPanel {

    // TODO: Watch the directories of the sets and back up the changed files that pass the filter.

    public LiveWatchPanel() {
        super(BackupSets.LIVE_WATCH, BackupSet::new);
    }
}
