package com.ttetrafon.window;

import com.ttetrafon.util.Logger;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The bottom line of the window: the latest log message and the state of the connection. */
public class StatusBar extends JPanel {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Color WARNING = new Color(0xE5B84B);
    private static final Color ERROR = new Color(0xFF6B68);

    private final JLabel messageLabel = new JLabel(" ");

    /** @param onMessageClick called when the user clicks the log message. */
    public StatusBar(Runnable onMessageClick) {
        super(new BorderLayout(16, 0));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UIManager.getColor("Separator.foreground")),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        messageLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        messageLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                onMessageClick.run();
            }
        });
        add(messageLabel, BorderLayout.CENTER); // the label shortens the text with "..." to the width it gets

        // TODO: Show the actual state (not configured, connecting, connected, error) once there is a cloud provider.
        JLabel connectionLabel = new JLabel("\u25CF Not configured");
        connectionLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        connectionLabel.setToolTipText("Cloud provider connection");
        add(connectionLabel, BorderLayout.EAST);

        List<Logger.Message> recent =
                Logger.listen(message -> SwingUtilities.invokeLater(() -> showMessage(message)));
        if (!recent.isEmpty()) showMessage(recent.getLast());
    }

    private void showMessage(Logger.Message message) {
        String level = message.level() == Logger.Level.INFO ? "" : "[" + message.level() + "] ";
        messageLabel.setText(message.time().format(TIME) + " " + level + message.text());
        messageLabel.setToolTipText(message.toString());
        messageLabel.setForeground(switch (message.level()) {
            case INFO -> null; // the default colour
            case WARN -> WARNING;
            case ERROR -> ERROR;
        });
    }
}
