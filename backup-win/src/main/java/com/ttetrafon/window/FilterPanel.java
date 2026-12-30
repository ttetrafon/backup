package com.ttetrafon.window;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class FilterPanel extends JPanel {

    // TODO: Match files and directories within the selected directories against the rules, as rclone does with
    //       --filter-from: "+ pattern" includes, "- pattern" excludes, "#" starts a comment, blank lines are
    //       ignored, the first matching rule wins and anything that no rule matches is included.

    private final Supplier<List<String>> saved;
    private final JTextArea rules = new JTextArea();
    private final JButton updateButton = new JButton("Update");
    private final JButton revertButton = new JButton("Revert");

    /**
     * @param saved  reads the lines of the saved filter.
     * @param onSave saves the lines the user wrote.
     */
    public FilterPanel(Supplier<List<String>> saved, Consumer<List<String>> onSave) {
        super(new BorderLayout(0, 8));
        this.saved = saved;
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Filter"),
                BorderFactory.createEmptyBorder(8, 8, 12, 8)));

        rules.setText(savedText());
        rules.setToolTipText("One rule per line: + includes, - excludes, # is a comment. The first match wins.");
        add(new JScrollPane(rules), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.add(updateButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(revertButton);
        add(buttons, BorderLayout.SOUTH);

        updateButton.addActionListener(e -> {
            String text = rules.getText();
            onSave.accept(text.isEmpty() ? List.of() : List.of(text.split("\n", -1)));
            updateButtons();
        });
        revertButton.addActionListener(e -> rules.setText(savedText()));

        rules.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                updateButtons();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                updateButtons();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // Attributes only; the text is the same.
            }
        });
        updateButtons();
    }

    private String savedText() {
        return String.join("\n", saved.get());
    }

    /** Both buttons are only useful while the text differs from the saved filter. */
    private void updateButtons() {
        boolean changed = !rules.getText().equals(savedText());
        updateButton.setEnabled(changed);
        revertButton.setEnabled(changed);
    }
}
