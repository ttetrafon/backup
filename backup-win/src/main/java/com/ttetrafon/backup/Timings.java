package com.ttetrafon.backup;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * When a set is backed up: any number of date-times and repeated timings, and at most one interval.
 *
 * @param relative the interval, or null if none is set.
 */
public record Timings(List<Absolute> absolute, List<Repeated> repeated, Relative relative) {

    public enum Period {DAYS, WEEKS, MONTHS, YEARS}

    public enum Unit {MINUTES, HOURS, DAYS, WEEKS, MONTHS}

    /** A single backup at a local date and time, to the minute. */
    public record Absolute(LocalDateTime at) {
        private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

        @Override
        public String toString() {
            return FORMAT.format(at);
        }
    }

    /**
     * A backup at a local time every so many days, weeks, months or years.
     *
     * @param month the month when the period is years, otherwise null.
     * @param day   the day of the week (1 is Monday) or of the month; 0 when the period is days.
     * @param from  the date the timing was added, from which the periods are counted.
     */
    public record Repeated(int every, Period period, Month month, int day, LocalTime time, LocalDate from) {

        public Repeated {
            int lastDay = switch (period) {
                case DAYS -> 0;
                case WEEKS -> 7;
                case MONTHS -> 31;
                case YEARS -> month.maxLength(); // 29 for February
            };
            if (every < 1 || day < Math.min(1, lastDay) || day > lastDay) {
                throw new IllegalArgumentException("every " + every + " " + period + ", month " + month + ", day " + day);
            }
        }

        /** Whether the other timing is the same apart from the date it was added. */
        public boolean sameSchedule(Repeated other) {
            return equals(new Repeated(other.every, other.period, other.month, other.day, other.time, from));
        }

        @Override
        public String toString() {
            String on = switch (period) {
                case DAYS -> "";
                case WEEKS -> " on " + label(DayOfWeek.of(day));
                case MONTHS -> " on day " + day;
                case YEARS -> " on " + day + " " + label(month);
            };
            return "Every " + count(every, period) + on + " at " + time
                    + (every == 1 ? "" : " (counting from " + from + ")");
        }
    }

    public record Relative(int every, Unit unit) {
        @Override
        public String toString() {
            return "Every " + count(every, unit);
        }
    }

    /** The constant's name as shown to the user, for example "Monday". */
    public static String label(Enum<?> constant) {
        return constant.name().charAt(0) + constant.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private static String count(int every, Enum<?> unit) {
        String name = unit.name().toLowerCase(Locale.ROOT);
        return every + " " + (every == 1 ? name.substring(0, name.length() - 1) : name);
    }
}
