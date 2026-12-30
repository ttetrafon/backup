package com.ttetrafon.window;

import com.ttetrafon.backup.PeriodicBackupSets;

import javax.swing.*;
import java.awt.*;

public class PeriodicBackupPanel extends JPanel {

    private final JPanel setsPanel = new SetsPanel();

    public PeriodicBackupPanel() {
        super(new BorderLayout());

        JScrollPane scrollPane = new JScrollPane(setsPanel);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        JButton addSetButton = new JButton("Add Set");
        addSetButton.addActionListener(e -> scrollTo(show(PeriodicBackupSets.add())));

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8));
        footer.add(addSetButton);
        add(footer, BorderLayout.SOUTH);

        PeriodicBackupSets.all().forEach(this::show);
    }

    private PeriodicBackupSet show(PeriodicBackupSets.Entry entry) {
        PeriodicBackupSet[] set = new PeriodicBackupSet[1];
        set[0] = new PeriodicBackupSet(entry.id(), entry.name(), name -> PeriodicBackupSets.rename(entry.id(), name), () -> {
            PeriodicBackupSets.remove(entry.id());
            setsPanel.remove(set[0]);
            setsPanel.revalidate();
            setsPanel.repaint();
        });
        setsPanel.add(set[0]);
        setsPanel.revalidate();
        return set[0];
    }

    /** Scrolls so that the top of the set is in view, once it has been laid out. */
    private void scrollTo(PeriodicBackupSet set) {
        SwingUtilities
                .invokeLater(() -> set.scrollRectToVisible(new Rectangle(0, 0, 1, setsPanel.getVisibleRect().height)));
    }

    /**
     * Stacks the sets top to bottom, as wide as the visible area, so that they only
     * scroll vertically.
     */
    private static class SetsPanel extends JPanel implements Scrollable {

        SetsPanel() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
