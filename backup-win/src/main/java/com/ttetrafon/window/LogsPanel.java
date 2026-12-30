package com.ttetrafon.window;

import com.ttetrafon.util.LogSetting;
import com.ttetrafon.util.Logger;

import javax.swing.*;
import java.awt.*;

/** The latest log messages, oldest first, with the log settings below them. */
public class LogsPanel extends JPanel {

    private final DefaultListModel<Logger.Message> logModel = new DefaultListModel<>();
    private final JList<Logger.Message> logList = new JList<>(logModel);

    public LogsPanel() {
        super(new BorderLayout());
        add(new JScrollPane(logList), BorderLayout.CENTER);
        add(createSettings(), BorderLayout.SOUTH);

        logModel.addAll(Logger.listen(message -> SwingUtilities.invokeLater(() -> append(message))));
    }

    private JPanel createSettings() {
        JPanel settings = new JPanel(new GridBagLayout());
        settings.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Settings"),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));

        addSetting(settings, 0, "Max number of log files:", LogSetting.MAX_FILES);
        addSetting(settings, 1, "Max size of log file (MB):", LogSetting.MAX_FILE_SIZE_MB);
        addSetting(settings, 2, "Max number of messages in-app:", LogSetting.MAX_MESSAGES);
        return settings;
    }

    /**
     * Adds a field with the current value of the setting; every change is applied
     * and saved at once.
     */
    private void addSetting(JPanel settings, int row, String text, LogSetting setting) {
        JSpinner spinner = new JSpinner(
                new SpinnerNumberModel(setting.get(), LogSetting.MIN, LogSetting.MAX, 1));
        spinner.addChangeListener(e -> {
            setting.set((Integer) spinner.getValue());
            dropOldMessages();
        });

        JLabel label = new JLabel(text);
        label.setLabelFor(spinner);

        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(2, 4, 2, 4);
        c.anchor = GridBagConstraints.LINE_START;

        c.gridx = 0;
        settings.add(label, c);

        c.gridx = 1;
        c.weightx = 1; // takes the spare width, which keeps the rows at the left
        settings.add(spinner, c);
    }

    /** Follows the new messages, unless the user has scrolled up. */
    private void append(Logger.Message message) {
        boolean atEnd = logList.getLastVisibleIndex() == logModel.getSize() - 1;
        logModel.addElement(message);
        dropOldMessages();
        if (atEnd)
            logList.ensureIndexIsVisible(logModel.getSize() - 1);
    }

    private void dropOldMessages() {
        int excess = logModel.getSize() - LogSetting.MAX_MESSAGES.get();
        if (excess > 0)
            logModel.removeRange(0, excess - 1);
    }
}
