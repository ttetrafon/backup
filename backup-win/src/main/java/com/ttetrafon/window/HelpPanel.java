package com.ttetrafon.window;

import com.ttetrafon.util.Logger;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Instructions for the user, from the help.html resource. */
public class HelpPanel extends JPanel {

    private static final String HELP_FILE = "/help.html";

    public HelpPanel() {
        super(new BorderLayout());

        JEditorPane help = new JEditorPane();
        help.setContentType("text/html");
        help.setEditable(false);
        help.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true); // the font and colours of the theme
        help.setText(read());
        help.setCaretPosition(0); // start at the top

        add(new JScrollPane(help), BorderLayout.CENTER);
    }

    private static String read() {
        try (InputStream stream = HelpPanel.class.getResourceAsStream(HELP_FILE)) {
            if (stream == null)
                throw new IOException("Resource not found");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Logger.error("Failed to read " + HELP_FILE, e);
            return "The help could not be loaded.";
        }
    }
}
