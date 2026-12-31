package com.ttetrafon.window;

import com.ttetrafon.backup.EncryptionSettings;
import com.ttetrafon.backup.EncryptionSettings.Change;
import com.ttetrafon.crypto.EncryptionException;
import com.ttetrafon.util.Logger;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

/** "Encryption" section: sets up, unlocks or changes the encryption, depending on its state. */
public class EncryptionPanel extends JPanel {

    private final EncryptionSettings settings;

    public EncryptionPanel(EncryptionSettings settings) {
        super(new BorderLayout(0, 8));
        this.settings = settings;
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Encryption"),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        showState();
    }

    private void showState() {
        removeAll();
        switch (settings.state()) {
            case NOT_SET_UP -> {
                addDescription("Not set up. Your files will be encrypted on this computer before they are uploaded. "
                        + "Choose a passphrase and store it safely: without it, or the recovery key you get next, "
                        + "nobody can read the backup.\n\n"
                        + "Set this up on one computer only. The same passphrase entered on another one makes a "
                        + "different key. Other computers will join through the cloud, in a later version.");
                add(new NewPassphrasePanel("Passphrase:", "Set up encryption",
                        passphrase -> run(() -> settings.prepareSetUp(passphrase), "Encryption set up")));
            }
            case UNLOCKED -> {
                addDescription("Ready. The key is protected by your Windows account, so the passphrase is not needed "
                        + "on this computer. If you have lost the passphrase or the recovery key, replace it here.");
                add(new NewPassphrasePanel("New passphrase:", "Change passphrase",
                        passphrase -> run(() -> settings.preparePassphrase(passphrase), "Passphrase changed")));
                add(createRecoveryRow(), BorderLayout.SOUTH);
            }
            case LOCKED -> {
                addDescription("Locked. Windows cannot read the key, for example because the settings were copied "
                        + "from another computer or user. Enter your passphrase or recovery key.");
                add(createUnlockRow());
            }
            case DAMAGED -> addDescription("The encryption settings in the settings file are damaged. They have been "
                    + "left as they are, because they may hold your only key. Restore the file from a copy, then "
                    + "restart the application.");
        }
        revalidate();
        repaint();
    }

    private void addDescription(String text) {
        JTextArea description = new JTextArea(text);
        description.setEditable(false);
        description.setFocusable(false);
        description.setOpaque(false);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setFont(UIManager.getFont("Label.font"));
        add(description, BorderLayout.NORTH);
    }

    private JPanel createUnlockRow() {
        JPasswordField secret = new JPasswordField(36);
        JButton unlock = new JButton("Unlock");
        Runnable submit = () -> {
            String text = new String(secret.getPassword());
            if (!text.isBlank()) run(() -> settings.prepareUnlock(text), "Encryption unlocked");
        };
        unlock.addActionListener(e -> submit.run());
        secret.addActionListener(e -> submit.run()); // Enter

        JLabel label = new JLabel("Passphrase or recovery key:");
        label.setLabelFor(secret);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        row.add(label);
        row.add(secret);
        row.add(unlock);
        return row;
    }

    private JPanel createRecoveryRow() {
        JButton replace = new JButton("New recovery key...");
        replace.addActionListener(e -> {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Create a new recovery key? The current one will stop working.",
                    "New recovery key", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer == JOptionPane.YES_OPTION) run(settings::prepareRecoveryKey, "Recovery key replaced");
        });
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        row.add(replace);
        return row;
    }

    /** Prepares the change in the background, with the section disabled, then saves and shows the result. */
    private void run(Callable<Change> prepare, String logMessage) {
        setEnabledDeep(this, false);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<Change, Void>() {
            @Override
            protected Change doInBackground() throws Exception {
                return prepare.call();
            }

            @Override
            protected void done() {
                setCursor(null);
                try {
                    Change change = get();
                    settings.save(change);
                    Logger.info(logMessage);
                    showState();
                    change.recoveryKey().ifPresent(EncryptionPanel.this::showRecoveryKey);
                } catch (ExecutionException e) {
                    showState();
                    showFailure(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void showFailure(Throwable cause) {
        String message;
        if (cause instanceof EncryptionException) {
            message = "That is not the passphrase or the recovery key.";
        } else {
            Logger.error("The encryption could not be changed", cause);
            message = "The encryption could not be changed. See the Logs tab for details.";
        }
        JOptionPane.showMessageDialog(this, message, "Encryption", JOptionPane.WARNING_MESSAGE);
    }

    private void showRecoveryKey(String recoveryKey) {
        JOptionPane.showMessageDialog(this, createRecoveryKeyMessage(recoveryKey), "Recovery key",
                JOptionPane.INFORMATION_MESSAGE);
    }

    static JPanel createRecoveryKeyMessage(String recoveryKey) {
        JTextField field = new JTextField(recoveryKey);
        field.setEditable(false);
        field.setFont(new Font(Font.MONOSPACED, Font.PLAIN, field.getFont().getSize()));

        JButton copy = new JButton("Copy");
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(recoveryKey), null));

        JPanel message = new JPanel(new BorderLayout(8, 8));
        message.add(new JLabel("<html>This key opens the backup if you lose the passphrase.<br>"
                + "Store it now, away from this computer. <b>It is not shown again.</b></html>"), BorderLayout.NORTH);
        message.add(field, BorderLayout.CENTER);
        message.add(copy, BorderLayout.EAST);
        return message;
    }

    private static void setEnabledDeep(Container container, boolean enabled) {
        for (Component component : container.getComponents()) {
            component.setEnabled(enabled);
            if (component instanceof Container inner) setEnabledDeep(inner, enabled);
        }
    }
}
