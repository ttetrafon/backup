package com.ttetrafon.window;

import com.ttetrafon.watcher.WatchedDirectoriesModel;

import javax.swing.*;
import java.awt.*;

public class PeriodicBackupPanel extends JPanel {

    public PeriodicBackupPanel() {
        super(new BorderLayout());

        WatchedDirectoriesModel modelBackup = new WatchedDirectoriesModel();

        AddDirectoryPanel addDirectoryPanel = new AddDirectoryPanel(path -> {
            if (!modelBackup.add(path)) {
                JOptionPane.showMessageDialog(this, "That directory is already in the list.",
                        "Already added", JOptionPane.INFORMATION_MESSAGE);
            }
        });
        addDirectoryPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(addDirectoryPanel, BorderLayout.NORTH);

        DirectoryListPanel directoryListPanel = new DirectoryListPanel(modelBackup);
        directoryListPanel.setBorder(BorderFactory.createEmptyBorder(0, 12, 12, 12));
        add(directoryListPanel, BorderLayout.CENTER);
    }
}
