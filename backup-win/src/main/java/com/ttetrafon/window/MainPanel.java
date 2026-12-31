package com.ttetrafon.window;

import com.ttetrafon.backup.EncryptionSettings;

import javax.swing.*;
import java.awt.*;

/** "Main" tab: the settings that apply to the whole application. */
public class MainPanel extends JPanel {

    public MainPanel() {
        super(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        add(new EncryptionPanel(EncryptionSettings.INSTANCE), BorderLayout.NORTH);
    }
}
