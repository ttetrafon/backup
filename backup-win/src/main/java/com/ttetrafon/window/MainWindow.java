package com.ttetrafon.window;

import com.ttetrafon.Constants;
import com.ttetrafon.util.LocalSettings;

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
        tabs.addTab("Live Watch", new LiveWatchPanel());
        tabs.addTab("Cloud Provider", new JPanel());
        add(tabs, BorderLayout.CENTER);
        addSaveWarning();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowIconified(WindowEvent e) {
                setVisible(false);
                setExtendedState(NORMAL); // required to open again
            }
        });
    }

    /** A warning below the tabs, shown only while the settings cannot be saved. */
    private void addSaveWarning() {
        JTextArea warning = new JTextArea();
        warning.setEditable(false);
        warning.setLineWrap(true);
        warning.setWrapStyleWord(true);
        warning.setForeground(new Color(0xFF6B68));
        warning.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(warning, BorderLayout.SOUTH);

        Runnable update = () -> {
            var problem = LocalSettings.instance.saveProblem();
            warning.setText(problem.orElse(""));
            warning.setVisible(problem.isPresent());
            revalidate();
        };
        LocalSettings.instance.onSaveProblemChange(update);
        update.run();
    }

    public void showWindow() {
        setVisible(true);
        setExtendedState(NORMAL);
        toFront();
        requestFocus();
    }
}
