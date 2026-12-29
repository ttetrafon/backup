package com.ttetrafon.window;

import com.ttetrafon.Constants;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class MainWindow extends JFrame {

    public MainWindow() {
        super("System Intelligence: Windows Backup Utility (v" + Constants.APP_VERSION + ")");
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setSize(800, 600);
        setLocationRelativeTo(null); // center on screen

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Main", new JPanel());
        tabs.addTab("Periodic Backup", new PeriodicBackupPanel());
        tabs.addTab("Live Watch", new JPanel());
        tabs.addTab("Cloud Provider", new JPanel());
        add(tabs, BorderLayout.CENTER);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowIconified(WindowEvent e) {
                setVisible(false);
                setExtendedState(NORMAL); // required to open again
            }
        });
    }

    public void showWindow() {
        setVisible(true);
        setExtendedState(NORMAL);
        toFront();
        requestFocus();
    }
}
