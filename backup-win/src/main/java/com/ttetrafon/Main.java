package com.ttetrafon;

import com.formdev.flatlaf.FlatDarkLaf;
import com.ttetrafon.util.LocalSettings;
import com.ttetrafon.util.LogSetting;
import com.ttetrafon.util.Logger;
import com.ttetrafon.window.MainWindow;
import com.ttetrafon.window.Singleton;

import javax.swing.*;
import java.awt.*;

public class Main {

    private static volatile MainWindow window;

    static void main() {
        LocalSettings.initialise();
        LogSetting.load();

        boolean first = Singleton.acquire(() -> SwingUtilities.invokeLater(() -> {
            if (window != null)
                window.showWindow();
        }));
        if (!first)
            return;

        // Only now, so that a second launch does not leave a log file behind.
        LocalSettings.instance.directory()
                .ifPresent(directory -> Logger.start(directory.resolve(Constants.LOGS_DIRECTORY)));
        Logger.info("SI Backup v" + Constants.APP_VERSION + " started");

        FlatDarkLaf.setup();

        SwingUtilities.invokeLater(() -> {
            if (!SystemTray.isSupported())
                return;

            window = new MainWindow();

            PopupMenu menu = new PopupMenu();
            MenuItem open = new MenuItem("Open");
            menu.add(open);
            menu.addSeparator();
            MenuItem backupNow = new MenuItem("Backup Now");
            menu.add(backupNow);
            menu.addSeparator();
            MenuItem exit = new MenuItem("Exit");
            menu.add(exit);

            Image img = Toolkit.getDefaultToolkit()
                    .getImage(Main.class.getResource("/icon.png"));
            TrayIcon icon = new TrayIcon(img, "SI Backup", menu);
            icon.setImageAutoSize(true);

            open.addActionListener(e -> window.showWindow());
            icon.addActionListener(e -> window.showWindow());
            exit.addActionListener(e -> System.exit(0));

            exit.addActionListener(e -> {
                Singleton.release();
                SystemTray.getSystemTray().remove(icon);
                System.exit(0);
            });

            try {
                SystemTray.getSystemTray().add(icon);
            } catch (AWTException e) {
                Logger.error("Failed to add the tray icon", e);
            }
        });
    }
}
