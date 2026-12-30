package com.ttetrafon.window;

import com.ttetrafon.backup.BackupSets;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;

/** A named set of directories with its options and filter, saved in the given sets. */
public class BackupSet extends JPanel {

    private static final int MAX_NAME_LENGTH = 50;

    private final JLabel nameLabel = new JLabel();
    private final Consumer<String> onRename;
    /** The sections above the directories and the filter, top to bottom. */
    private final JPanel sections = new JPanel();

    /** @param onRemove called after the user confirmed that the set should be removed. */
    public BackupSet(BackupSets sets, BackupSets.Entry entry, Runnable onRemove) {
        super(new BorderLayout());
        int id = entry.id();
        this.onRename = name -> sets.rename(id, name);
        // Same outline as the titled sections inside; the name is in the header, next to its button.
        setBorder(BorderFactory.createCompoundBorder(
                UIManager.getBorder("TitledBorder.border"),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));

        add(createHeader(id, entry.name()), BorderLayout.NORTH);

        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        addSection(new SetOptionsPanel(sets.active(id), active -> sets.setActive(id, active),
                sets.syncType(id), syncType -> sets.setSyncType(id, syncType)));

        JPanel content = new JPanel(new BorderLayout());
        content.add(sections, BorderLayout.NORTH);
        content.add(createDirectoriesAndFilter(sets, id), BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);

        add(createFooter(onRemove), BorderLayout.SOUTH);
    }

    /** Adds a section below the options and above the directories and the filter. */
    protected void addSection(JPanel section) {
        sections.add(section);
    }

    /** The directories, with the filter to their right in a third of the width. */
    private static JPanel createDirectoriesAndFilter(BackupSets sets, int id) {
        JPanel row = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;

        c.weightx = 2;
        row.add(sharingWidth(new DirectoriesPanel(sets.directories(id),
                directories -> sets.setDirectories(id, directories))), c);

        c.weightx = 1;
        row.add(sharingWidth(new FilterPanel(() -> sets.filter(id),
                filter -> sets.setFilter(id, filter))), c);
        return row;
    }

    /** Without a preferred width of its own, the panel's width comes only from its layout weight. */
    private static JPanel sharingWidth(JPanel panel) {
        panel.setPreferredSize(new Dimension(0, panel.getPreferredSize().height));
        return panel;
    }

    /** "[id] name" with a "Rename" button, which swaps the name for a text field with "OK" and "Cancel". */
    private JPanel createHeader(int id, String name) {
        JLabel idLabel = new JLabel("[" + id + "]");
        idLabel.putClientProperty("FlatLaf.styleClass", "h4");
        nameLabel.putClientProperty("FlatLaf.styleClass", "h4");
        nameLabel.putClientProperty("html.disable", Boolean.TRUE); // show the name as typed
        nameLabel.setText(name);

        JTextField nameField = new JTextField(24);
        JButton renameButton = new JButton("Rename");
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");

        Consumer<Boolean> setEditing = editing -> {
            nameLabel.setVisible(!editing);
            renameButton.setVisible(!editing);
            nameField.setVisible(editing);
            okButton.setVisible(editing);
            cancelButton.setVisible(editing);
            revalidate();
            repaint();
        };
        setEditing.accept(false);

        renameButton.addActionListener(e -> {
            nameField.setText(nameLabel.getText());
            setEditing.accept(true);
            nameField.selectAll();
            nameField.requestFocusInWindow();
        });

        ActionListener confirm = e -> {
            if (rename(nameField.getText().trim())) setEditing.accept(false);
        };
        okButton.addActionListener(confirm);
        nameField.addActionListener(confirm); // Enter
        cancelButton.addActionListener(e -> setEditing.accept(false));
        nameField.registerKeyboardAction(e -> setEditing.accept(false),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_FOCUSED);

        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        header.add(idLabel);
        header.add(nameLabel);
        header.add(nameField);
        header.add(renameButton);
        header.add(okButton);
        header.add(cancelButton);
        return header;
    }

    /** @return false if the name was refused, after telling the user why. */
    private boolean rename(String name) {
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            JOptionPane.showMessageDialog(this, "The name must have 1 to " + MAX_NAME_LENGTH + " characters.",
                    "Invalid name", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        if (!name.equals(nameLabel.getText())) {
            nameLabel.setText(name);
            onRename.accept(name);
        }
        return true;
    }

    private JPanel createFooter(Runnable onRemove) {
        JButton removeButton = new JButton("Remove set");
        removeButton.addActionListener(e -> {
            int answer = JOptionPane.showConfirmDialog(this, "Remove \"" + nameLabel.getText() + "\"?",
                    "Remove set", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer == JOptionPane.YES_OPTION) onRemove.run();
        });

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 4));
        footer.add(removeButton);
        return footer;
    }
}
