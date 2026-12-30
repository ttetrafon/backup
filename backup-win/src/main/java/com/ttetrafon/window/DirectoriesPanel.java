package com.ttetrafon.window;

import com.ttetrafon.watcher.WatchedDirectoriesModel;

import javax.swing.*;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import java.awt.*;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

public class DirectoriesPanel extends JPanel {

    /** @param onChange told about the directories every time the user changes them. */
    public DirectoriesPanel(List<Path> directories, Consumer<List<Path>> onChange) {
        super(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Directories"));

        WatchedDirectoriesModel modelBackup = new WatchedDirectoriesModel();
        directories.forEach(modelBackup::add);
        modelBackup.addListDataListener(new ListDataListener() {
            @Override
            public void intervalAdded(ListDataEvent e) {
                onChange.accept(modelBackup.snapshot());
            }

            @Override
            public void intervalRemoved(ListDataEvent e) {
                onChange.accept(modelBackup.snapshot());
            }

            @Override
            public void contentsChanged(ListDataEvent e) {
                onChange.accept(modelBackup.snapshot());
            }
        });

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
