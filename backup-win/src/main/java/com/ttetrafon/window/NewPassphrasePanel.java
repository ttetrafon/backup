package com.ttetrafon.window;

import com.ttetrafon.crypto.Passphrase;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.function.Consumer;

/** Fields to generate or type a new passphrase, with its strength and a button to use it. */
class NewPassphrasePanel extends JPanel {

    private static final int COLUMNS = 36;

    private final JPasswordField passphrase = new JPasswordField(COLUMNS);
    private final JPasswordField repeated = new JPasswordField(COLUMNS);
    private final JCheckBox show = new JCheckBox("Show");
    private final JProgressBar strength = new JProgressBar(0, 100);
    private final JLabel hint = new JLabel(" ");
    private final JButton submit;
    private final char hiddenCharacter = passphrase.getEchoChar();

    /** @param onSubmit receives a passphrase that is strong and was repeated correctly. */
    NewPassphrasePanel(String label, String submitText, Consumer<String> onSubmit) {
        super(new GridBagLayout());
        submit = new JButton(submitText);

        JButton generate = new JButton("Generate");
        generate.setToolTipText("Six random words, which are easier to write down than a password");
        generate.addActionListener(e -> {
            show.setSelected(true); // it has to be seen to be stored
            updateVisibility();
            passphrase.setText(Passphrase.generate());
            passphrase.setCaretPosition(0);
        });
        show.addActionListener(e -> updateVisibility());
        submit.addActionListener(e -> onSubmit.accept(new String(passphrase.getPassword())));
        strength.setStringPainted(true);

        addRow(0, label, passphrase, generate, show);
        addRow(1, "Repeat:", repeated);
        addRow(2, "Strength:", strength);
        addRow(3, "", hint);
        addRow(4, "", submit);

        DocumentListener listener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                update();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                update();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // Attributes only; the text is the same.
            }
        };
        passphrase.getDocument().addDocumentListener(listener);
        repeated.getDocument().addDocumentListener(listener);
        updateVisibility();
    }

    /** A passphrase that is visible does not have to be repeated, and can be copied. */
    private void updateVisibility() {
        boolean visible = show.isSelected();
        passphrase.setEchoChar(visible ? 0 : hiddenCharacter);
        passphrase.putClientProperty("JPasswordField.cutCopyAllowed", visible);
        repeated.setEnabled(!visible);
        repeated.setText("");
        update();
    }

    private void update() {
        String text = new String(passphrase.getPassword());
        boolean strong = Passphrase.isStrong(text);
        boolean matches = show.isSelected() || text.equals(new String(repeated.getPassword()));

        strength.setValue(Passphrase.strengthPercent(text));
        strength.setString(text.isEmpty() ? "" : strong ? "Strong" : "Too weak");
        hint.setText(text.isEmpty() || strong && matches ? " "
                : strong ? "Repeat the same passphrase." : "Use more words or characters, or generate one.");
        submit.setEnabled(strong && matches);
    }

    private void addRow(int row, String text, JComponent... controls) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(2, 4, 2, 4);
        c.anchor = GridBagConstraints.LINE_START;

        JLabel label = new JLabel(text);
        label.setLabelFor(controls[0]);
        add(label, c);

        for (int i = 0; i < controls.length; i++) {
            c.gridx = i + 1;
            c.fill = i == 0 && !(controls[0] instanceof JButton)
                    ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
            add(controls[i], c);
        }

        if (row == 0) {
            c.gridx = controls.length + 1;
            c.weightx = 1; // takes the spare width, which keeps the rows at the left
            add(Box.createHorizontalGlue(), c);
        }
    }
}
