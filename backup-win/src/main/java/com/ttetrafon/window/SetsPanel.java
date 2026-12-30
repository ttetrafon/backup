package com.ttetrafon.window;

import com.ttetrafon.backup.BackupSets;

import javax.swing.*;
import java.awt.*;

/** A scrollable list of saved backup sets, with a button to add one. */
public class SetsPanel extends JPanel {

    /** Creates the component for a set. */
    @FunctionalInterface
    protected interface SetFactory {
        BackupSet create(BackupSets sets, BackupSets.Entry entry, Runnable onRemove);
    }

    private final BackupSets sets;
    private final SetFactory factory;
    private final JPanel list = new SetList();

    protected SetsPanel(BackupSets sets, SetFactory factory) {
        super(new BorderLayout());
        this.sets = sets;
        this.factory = factory;

        JScrollPane scrollPane = new JScrollPane(list);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        JButton addSetButton = new JButton("Add Set");
        addSetButton.addActionListener(e -> scrollTo(show(sets.add())));

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8));
        footer.add(addSetButton);
        add(footer, BorderLayout.SOUTH);

        sets.all().forEach(this::show);
    }

    private BackupSet show(BackupSets.Entry entry) {
        BackupSet[] set = new BackupSet[1];
        set[0] = factory.create(sets, entry, () -> {
            sets.remove(entry.id());
            list.remove(set[0]);
            list.revalidate();
            list.repaint();
        });
        list.add(set[0]);
        list.revalidate();
        return set[0];
    }

    /** Scrolls so that the top of the set is in view, once it has been laid out. */
    private void scrollTo(BackupSet set) {
        SwingUtilities
                .invokeLater(() -> set.scrollRectToVisible(new Rectangle(0, 0, 1, list.getVisibleRect().height)));
    }

    /**
     * Stacks the sets top to bottom, as wide as the visible area, so that they only
     * scroll vertically.
     */
    private static class SetList extends JPanel implements Scrollable {

        SetList() {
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
