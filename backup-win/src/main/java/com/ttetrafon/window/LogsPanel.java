package com.ttetrafon.window;

import com.ttetrafon.util.Logger;

import javax.swing.*;
import java.awt.*;

/** The latest log messages, oldest first. */
public class LogsPanel extends JPanel {

    private final DefaultListModel<Logger.Message> logModel = new DefaultListModel<>();
    private final JList<Logger.Message> logList = new JList<>(logModel);

    public LogsPanel() {
        super(new BorderLayout());
        add(new JScrollPane(logList), BorderLayout.CENTER);

        logModel.addAll(Logger.listen(message -> SwingUtilities.invokeLater(() -> append(message))));
    }

    /** Follows the new messages, unless the user has scrolled up. */
    private void append(Logger.Message message) {
        boolean atEnd = logList.getLastVisibleIndex() == logModel.getSize() - 1;
        if (logModel.getSize() >= Logger.MAX_RECENT) logModel.remove(0);
        logModel.addElement(message);
        if (atEnd) logList.ensureIndexIsVisible(logModel.getSize() - 1);
    }
}
