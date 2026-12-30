package com.ttetrafon.window;

import com.ttetrafon.backup.Timings;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;

public class TimingPanel extends JPanel {

    // TODO: Schedule the backups from the listed timings. The relative countdown starts when the app starts
    //       and restarts after each backup. Decide what to do about absolute times missed while the app
    //       was closed or the PC was asleep, and about repeated days that do not exist (day 31 in a
    //       shorter month, 29 February).
    // TODO: Remove absolute timings from the list and the settings after they have passed.

    private final JSpinner absoluteDateSpinner =
            new JSpinner(new SpinnerDateModel(nextFullHour(), null, null, Calendar.DAY_OF_MONTH));
    private final JSpinner absoluteTimeSpinner =
            new JSpinner(new SpinnerDateModel(nextFullHour(), null, null, Calendar.MINUTE));

    private final JSpinner everySpinner = new JSpinner(new SpinnerNumberModel(1, 1, 999, 1));
    private final JComboBox<Timings.Period> periodBox = new JComboBox<>(Timings.Period.values());
    private final JComboBox<DayOfWeek> weekdayBox = new JComboBox<>(DayOfWeek.values());
    private final JComboBox<Month> monthBox = new JComboBox<>(Month.values());
    private final SpinnerNumberModel dayModel = new SpinnerNumberModel(1, 1, 31, 1);
    private final JSpinner timeSpinner =
            new JSpinner(new SpinnerDateModel(nextFullHour(), null, null, Calendar.MINUTE));

    private final JSpinner intervalSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 999, 1));
    private final Map<Timings.Unit, JRadioButton> unitButtons = new EnumMap<>(Timings.Unit.class);

    private final List<Timings.Absolute> absolute;
    private final List<Timings.Repeated> repeated;
    private Timings.Relative relative;
    private final Consumer<Timings> onChange;

    private final DefaultListModel<Object> timingModel = new DefaultListModel<>();
    private final JList<Object> timingList = new JList<>(timingModel);
    private final JButton removeButton = new JButton("Remove selected");

    /** @param onChange told about the timings every time the user changes them. */
    public TimingPanel(Timings timings, Consumer<Timings> onChange) {
        super(new BorderLayout(0, 8));
        this.absolute = new ArrayList<>(timings.absolute());
        this.repeated = new ArrayList<>(timings.repeated());
        this.relative = timings.relative();
        this.onChange = onChange;
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Timing"),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));

        add(createInputs(), BorderLayout.NORTH);

        timingList.setVisibleRowCount(4);
        add(new JScrollPane(timingList), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.add(removeButton);
        add(buttons, BorderLayout.SOUTH);

        removeButton.setEnabled(false);
        timingList.addListSelectionListener(e -> removeButton.setEnabled(!timingList.isSelectionEmpty()));
        removeButton.addActionListener(e -> removeSelected());
        timingList.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "removeSelected");
        timingList.getActionMap().put("removeSelected", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                removeSelected();
            }
        });

        showTimings();
    }

    private static Date nextFullHour() {
        return Date.from(Instant.now().plus(1, ChronoUnit.HOURS)
                .atZone(ZoneId.systemDefault()).truncatedTo(ChronoUnit.HOURS).toInstant());
    }

    /** The date and time chosen in the spinner, to the minute. */
    private static LocalDateTime valueOf(JSpinner spinner) {
        return LocalDateTime.ofInstant(((Date) spinner.getValue()).toInstant(), ZoneId.systemDefault())
                .truncatedTo(ChronoUnit.MINUTES);
    }

    private void addAbsolute() {
        Timings.Absolute timing = new Timings.Absolute(
                valueOf(absoluteDateSpinner).toLocalDate().atTime(valueOf(absoluteTimeSpinner).toLocalTime()));

        if (!timing.at().isAfter(LocalDateTime.now())) {
            showMessage("The backup time must be in the future.");
        } else if (absolute.contains(timing)) {
            showMessage("That time is already in the list.");
        } else {
            absolute.add(timing);
            changed();
        }
    }

    private void addRepeated() {
        Timings.Period period = (Timings.Period) periodBox.getSelectedItem();
        int day = switch (period) {
            case DAYS -> 0;
            case WEEKS -> ((DayOfWeek) weekdayBox.getSelectedItem()).getValue();
            case MONTHS, YEARS -> dayModel.getNumber().intValue();
        };
        Month month = period == Timings.Period.YEARS ? (Month) monthBox.getSelectedItem() : null;
        Timings.Repeated timing = new Timings.Repeated((Integer) everySpinner.getValue(), period, month, day,
                valueOf(timeSpinner).toLocalTime(), LocalDate.now());

        if (repeated.stream().anyMatch(timing::sameSchedule)) {
            showMessage("That repeated timing is already in the list.");
        } else {
            repeated.add(timing);
            changed();
        }
    }

    private void setRelative() {
        unitButtons.forEach((unit, button) -> {
            if (button.isSelected()) relative = new Timings.Relative((Integer) intervalSpinner.getValue(), unit);
        });
        changed();
    }

    private void removeSelected() {
        for (Object timing : timingList.getSelectedValuesList()) {
            if (timing.equals(relative)) relative = null;
            else if (!repeated.remove(timing)) absolute.remove(timing);
        }
        changed();
    }

    private void changed() {
        showTimings();
        onChange.accept(new Timings(List.copyOf(absolute), List.copyOf(repeated), relative));
    }

    /** The interval first, then the repeated timings from the shortest period, then the date-times in order. */
    private void showTimings() {
        absolute.sort(Comparator.comparing(Timings.Absolute::at));
        repeated.sort(Comparator.comparing(Timings.Repeated::period).thenComparing(Timings.Repeated::every)
                .thenComparing(Timings.Repeated::month, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(Timings.Repeated::day).thenComparing(Timings.Repeated::time));
        timingModel.clear();
        if (relative != null) timingModel.addElement(relative);
        repeated.forEach(timingModel::addElement);
        absolute.forEach(timingModel::addElement);
    }

    private void showMessage(String message) {
        JOptionPane.showMessageDialog(this, message, "Timing not added", JOptionPane.INFORMATION_MESSAGE);
    }

    private JPanel createInputs() {
        JPanel inputs = new JPanel(new GridBagLayout());

        absoluteDateSpinner.setEditor(new JSpinner.DateEditor(absoluteDateSpinner, "yyyy-MM-dd"));
        absoluteTimeSpinner.setEditor(new JSpinner.DateEditor(absoluteTimeSpinner, "HH:mm"));

        JPanel absoluteRow = createRow();
        absoluteRow.add(absoluteDateSpinner);
        absoluteRow.add(new JLabel("at"));
        absoluteRow.add(absoluteTimeSpinner);

        JButton addButton = new JButton("Add");
        addButton.addActionListener(e -> addAbsolute());

        JButton addRepeatedButton = new JButton("Add");
        addRepeatedButton.addActionListener(e -> addRepeated());

        JPanel relativeRow = createRow();
        relativeRow.add(new JLabel("Every"));
        relativeRow.add(intervalSpinner);
        ButtonGroup unitGroup = new ButtonGroup();
        Timings.Unit selected = relative == null ? Timings.Unit.HOURS : relative.unit();
        for (Timings.Unit unit : Timings.Unit.values()) {
            JRadioButton button = new JRadioButton(unit.name().toLowerCase(Locale.ROOT), unit == selected);
            unitButtons.put(unit, button);
            unitGroup.add(button);
            relativeRow.add(button);
        }
        if (relative != null) intervalSpinner.setValue(Math.min(relative.every(), 999));

        JButton setButton = new JButton("Set");
        setButton.addActionListener(e -> setRelative());

        addInputRow(inputs, 0, "Absolute:", absoluteRow, addButton);
        addInputRow(inputs, 1, "Repeated:", createRepeatedRow(), addRepeatedButton);
        addInputRow(inputs, 2, "Relative:", relativeRow, setButton);

        return inputs;
    }

    /** "Every", a number and a period, then the day within the period (if it has one) and the time. */
    private JPanel createRepeatedRow() {
        timeSpinner.setEditor(new JSpinner.DateEditor(timeSpinner, "HH:mm"));
        periodBox.setRenderer(new LabelRenderer());
        weekdayBox.setRenderer(new LabelRenderer());
        weekdayBox.setMaximumRowCount(7);
        monthBox.setRenderer(new LabelRenderer());
        monthBox.setMaximumRowCount(12);

        JLabel onLabel = new JLabel("on");
        JLabel dayLabel = new JLabel("on day");
        JSpinner daySpinner = new JSpinner(dayModel);

        Runnable showDayControl = () -> {
            Timings.Period period = (Timings.Period) periodBox.getSelectedItem();
            boolean weeks = period == Timings.Period.WEEKS;
            boolean months = period == Timings.Period.MONTHS;
            boolean years = period == Timings.Period.YEARS;
            onLabel.setVisible(weeks || years);
            weekdayBox.setVisible(weeks);
            dayLabel.setVisible(months);
            daySpinner.setVisible(months || years);
            monthBox.setVisible(years);

            int lastDay = years ? ((Month) monthBox.getSelectedItem()).maxLength() : 31;
            dayModel.setMaximum(lastDay);
            dayModel.setValue(Math.min(dayModel.getNumber().intValue(), lastDay));
        };
        periodBox.addActionListener(e -> showDayControl.run());
        monthBox.addActionListener(e -> showDayControl.run());
        showDayControl.run();

        JPanel row = createRow();
        row.add(new JLabel("Every"));
        row.add(everySpinner);
        row.add(periodBox);
        row.add(onLabel);
        row.add(weekdayBox);
        row.add(dayLabel);
        row.add(daySpinner);
        row.add(monthBox);
        row.add(new JLabel("at"));
        row.add(timeSpinner);
        return row;
    }

    /** Shows enum constants as words, for example "Monday". */
    private static class LabelRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            return super.getListCellRendererComponent(list, Timings.label((Enum<?>) value),
                    index, isSelected, cellHasFocus);
        }
    }

    private static JPanel createRow() {
        return new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    }

    private static void addInputRow(JPanel inputs, int row, String label, JPanel controls, JButton button) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(2, 4, 2, 4);
        c.fill = GridBagConstraints.HORIZONTAL;

        c.gridx = 0;
        inputs.add(new JLabel(label), c);

        c.gridx = 1;
        c.weightx = 1;
        inputs.add(controls, c);

        c.gridx = 2;
        c.weightx = 0;
        inputs.add(button, c);
    }
}
