package com.ttetrafon.window;

import com.ttetrafon.backup.SyncType;

import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;

public class SetOptionsPanel extends JPanel {

    // TODO: Skip the sets that are not active, and copy in the direction of the
    // sync type.

    /**
     * @param onActiveChange   told whether the set is active every time the user
     *                         changes it.
     * @param onSyncTypeChange told about the sync type every time the user changes
     *                         it.
     */
    public SetOptionsPanel(boolean active, Consumer<Boolean> onActiveChange,
            SyncType syncType, Consumer<SyncType> onSyncTypeChange) {
        super(new GridBagLayout());
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Set Options"),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));

        JCheckBox activeBox = new JCheckBox();
        activeBox.setSelected(active);
        activeBox.addActionListener(e -> onActiveChange.accept(activeBox.isSelected()));

        JComboBox<SyncType> syncTypeBox = new JComboBox<>(SyncType.values());
        syncTypeBox.setSelectedItem(syncType);
        syncTypeBox.addActionListener(e -> onSyncTypeChange.accept((SyncType) syncTypeBox.getSelectedItem()));

        addOption(0, "Active:", activeBox);
        addOption(1, "Sync type:", syncTypeBox);
    }

    private void addOption(int row, String text, JComponent control) {
        JLabel label = new JLabel(text);
        label.setLabelFor(control);

        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(2, 4, 2, 4);
        c.anchor = GridBagConstraints.LINE_START;

        c.gridx = 0;
        add(label, c);

        c.gridx = 1;
        c.weightx = 1; // takes the spare width, which keeps the rows at the left
        add(control, c);
    }
}
