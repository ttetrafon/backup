package com.ttetrafon.backup;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.ttetrafon.Constants;
import com.ttetrafon.util.FileHandler;
import com.ttetrafon.util.LocalSettings;
import com.ttetrafon.util.Logger;

import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The backup sets of one kind in the settings, as an object of sets keyed by a
 * numeric identifier:
 * {@code {"1": {"name": "Set 1"}}}. Entries whose key is not a number are left
 * as they are and not shown.
 */
public class BackupSets {

    public static final BackupSets PERIODIC = new BackupSets(Constants.PERIODIC_BACKUP_SETS_KEY);
    /** These have no timings. */
    public static final BackupSets LIVE_WATCH = new BackupSets(Constants.LIVE_WATCH_SETS_KEY);

    public record Entry(int id, String name) {
    }

    private static final String NAME = "name";
    private static final String ACTIVE = "active";
    private static final String SYNC_TYPE = "sync-type";
    private static final String TIMINGS = "timings";
    private static final String ABSOLUTE = "absolute";
    private static final String AT = "at";
    private static final String REPEATED = "repeated";
    private static final String MONTH = "month";
    private static final String DAY = "day";
    private static final String TIME = "time";
    private static final String FROM = "from";
    private static final String RELATIVE = "relative";
    private static final String EVERY = "every";
    private static final String UNIT = "unit";
    private static final String DIRECTORIES = "directories";
    private static final String FILTER = "filter";
    private static final List<String> DEFAULT_FILTER = List.of("# Catch everything else", "+ **");

    private final String settingsKey;

    private BackupSets(String settingsKey) {
        this.settingsKey = settingsKey;
    }

    /** The sets in the order of their identifiers. */
    public List<Entry> all() {
        JsonObject sets = read();
        return sets.keySet().stream()
                .filter(BackupSets::isId)
                .map(key -> new Entry(Integer.parseInt(key), name(sets.get(key), key)))
                .sorted(Comparator.comparingInt(Entry::id))
                .toList();
    }

    /**
     * Adds a set with the identifier after the highest one in use, and saves it.
     */
    public Entry add() {
        int id = all().stream().mapToInt(Entry::id).max().orElse(0) + 1;
        Entry entry = new Entry(id, "Set " + id);

        JsonObject set = new JsonObject();
        set.addProperty(NAME, entry.name());
        JsonObject sets = read();
        sets.add(String.valueOf(id), set);
        write(sets);
        return entry;
    }

    /** Changes the name of the set and saves it. */
    public void rename(int id, String name) {
        update(id, set -> set.addProperty(NAME, name));
    }

    /** Whether the set is active, which it is unless saved otherwise. */
    public boolean active(int id) {
        JsonElement stored = object(read(), String.valueOf(id)).get(ACTIVE);
        if (stored == null)
            return true;
        if (stored.isJsonPrimitive() && stored.getAsJsonPrimitive().isBoolean())
            return stored.getAsBoolean();

        Logger.warn("Ignoring " + ACTIVE + " " + stored + " of set " + id + ": it is not true or false");
        return true;
    }

    public void setActive(int id, boolean active) {
        update(id, set -> set.addProperty(ACTIVE, active));
    }

    /** The saved sync type of the set, or two-way if none was saved. */
    public SyncType syncType(int id) {
        JsonElement stored = object(read(), String.valueOf(id)).get(SYNC_TYPE);
        if (stored == null)
            return SyncType.TWO_WAY;

        Optional<SyncType> type = stored.isJsonPrimitive() ? SyncType.fromKey(stored.getAsString()) : Optional.empty();
        if (type.isEmpty())
            Logger.warn("Ignoring unknown " + SYNC_TYPE + " " + stored + " of set " + id);
        return type.orElse(SyncType.TWO_WAY);
    }

    public void setSyncType(int id, SyncType syncType) {
        update(id, set -> set.addProperty(SYNC_TYPE, syncType.key()));
    }

    /**
     * The saved timings of the set; entries that cannot be understood are left out.
     */
    public Timings timings(int id) {
        JsonObject timings = object(object(read(), String.valueOf(id)), TIMINGS);

        List<Timings.Absolute> absolute = parseAll(timings, ABSOLUTE,
                entry -> new Timings.Absolute(LocalDateTime.parse(entry.get(AT).getAsString())));
        List<Timings.Repeated> repeated = parseAll(timings, REPEATED, BackupSets::parseRepeated);

        Timings.Relative relative = null;
        JsonObject entry = object(timings, RELATIVE);
        if (!entry.isEmpty()) {
            try {
                int every = entry.get(EVERY).getAsInt();
                if (every > 0) {
                    relative = new Timings.Relative(every, constant(Timings.Unit.class, entry.get(UNIT).getAsString()));
                }
            } catch (RuntimeException e) {
                Logger.warn("Ignoring interval " + entry + " of set " + id + ": " + e);
            }
        }

        return new Timings(absolute, repeated, relative);
    }

    private static Timings.Repeated parseRepeated(JsonObject entry) {
        Timings.Period period = constant(Timings.Period.class, entry.get(UNIT).getAsString());
        int day = switch (period) {
            case DAYS -> 0;
            case WEEKS -> constant(DayOfWeek.class, entry.get(DAY).getAsString()).getValue();
            case MONTHS, YEARS -> entry.get(DAY).getAsInt();
        };
        Month month = period == Timings.Period.YEARS ? constant(Month.class, entry.get(MONTH).getAsString()) : null;
        return new Timings.Repeated(entry.get(EVERY).getAsInt(), period, month, day,
                LocalTime.parse(entry.get(TIME).getAsString()), LocalDate.parse(entry.get(FROM).getAsString()));
    }

    /**
     * The parsed objects of the array stored under the key, without those that
     * cannot be understood.
     */
    private static <T> List<T> parseAll(JsonObject parent, String key, Function<JsonObject, T> parser) {
        List<T> parsed = new ArrayList<>();
        JsonElement stored = parent.get(key);
        if (stored != null && stored.isJsonArray()) {
            for (JsonElement element : stored.getAsJsonArray()) {
                try {
                    parsed.add(parser.apply(element.getAsJsonObject()));
                } catch (RuntimeException e) {
                    Logger.warn("Ignoring " + key + " timing " + element + ": " + e);
                }
            }
        }
        return List.copyOf(parsed);
    }

    public void setTimings(int id, Timings timings) {
        JsonArray absolute = new JsonArray();
        for (Timings.Absolute timing : timings.absolute()) {
            JsonObject entry = new JsonObject();
            entry.addProperty(AT, timing.at().toString());
            absolute.add(entry);
        }

        JsonArray repeated = new JsonArray();
        for (Timings.Repeated timing : timings.repeated()) {
            JsonObject entry = new JsonObject();
            entry.addProperty(EVERY, timing.every());
            entry.addProperty(UNIT, text(timing.period()));
            switch (timing.period()) {
                case DAYS -> {
                }
                case WEEKS -> entry.addProperty(DAY, text(DayOfWeek.of(timing.day())));
                case MONTHS -> entry.addProperty(DAY, timing.day());
                case YEARS -> {
                    entry.addProperty(MONTH, text(timing.month()));
                    entry.addProperty(DAY, timing.day());
                }
            }
            entry.addProperty(TIME, timing.time().toString());
            entry.addProperty(FROM, timing.from().toString());
            repeated.add(entry);
        }

        JsonObject stored = new JsonObject();
        stored.add(ABSOLUTE, absolute);
        stored.add(REPEATED, repeated);
        if (timings.relative() != null) {
            JsonObject entry = new JsonObject();
            entry.addProperty(EVERY, timings.relative().every());
            entry.addProperty(UNIT, text(timings.relative().unit()));
            stored.add(RELATIVE, entry);
        }
        update(id, set -> set.add(TIMINGS, stored));
    }

    /**
     * The saved directories of the set; text that is not a valid path is left out.
     */
    public List<Path> directories(int id) {
        JsonElement stored = object(read(), String.valueOf(id)).get(DIRECTORIES);
        if (stored == null || !stored.isJsonArray())
            return List.of();

        return stored.getAsJsonArray().asList().stream()
                .filter(JsonElement::isJsonPrimitive)
                .map(element -> FileHandler.toPath(element.getAsString()))
                .filter(Objects::nonNull)
                .toList();
    }

    public void setDirectories(int id, List<Path> directories) {
        JsonArray stored = new JsonArray();
        directories.forEach(directory -> stored.add(directory.toString()));
        update(id, set -> set.add(DIRECTORIES, stored));
    }

    /**
     * The filter of the set, as the lines the user wrote, or the default one if
     * none was saved.
     */
    public List<String> filter(int id) {
        JsonElement stored = object(read(), String.valueOf(id)).get(FILTER);
        if (stored == null || !stored.isJsonArray())
            return DEFAULT_FILTER;

        return stored.getAsJsonArray().asList().stream()
                .filter(JsonElement::isJsonPrimitive)
                .map(JsonElement::getAsString)
                .toList();
    }

    public void setFilter(int id, List<String> lines) {
        JsonArray stored = new JsonArray();
        lines.forEach(stored::add);
        update(id, set -> set.add(FILTER, stored));
    }

    public void remove(int id) {
        JsonObject sets = read();
        sets.remove(String.valueOf(id));
        write(sets);
    }

    /**
     * Applies the change to the stored set, keeping anything else stored for it,
     * and saves.
     * Does nothing if the set has been removed, so that a late change cannot bring
     * it back.
     */
    private void update(int id, Consumer<JsonObject> change) {
        JsonObject sets = read();
        if (!sets.has(String.valueOf(id)))
            return;
        JsonObject set = object(sets, String.valueOf(id));
        change.accept(set);
        sets.add(String.valueOf(id), set);
        write(sets);
    }

    /** The object stored under the key, or a new empty one. */
    private static JsonObject object(JsonObject parent, String key) {
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }

    private static <E extends Enum<E>> E constant(Class<E> type, String text) {
        return Enum.valueOf(type, text.toUpperCase(Locale.ROOT));
    }

    private static String text(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }

    private static boolean isId(String key) {
        return key.matches("[1-9][0-9]{0,8}");
    }

    private static String name(JsonElement set, String key) {
        if (set.isJsonObject()) {
            JsonElement name = set.getAsJsonObject().get(NAME);
            if (name != null && name.isJsonPrimitive())
                return name.getAsString();
        }
        return "Set " + key;
    }

    private JsonObject read() {
        return LocalSettings.instance.get(settingsKey)
                .filter(JsonElement::isJsonObject)
                .map(JsonElement::getAsJsonObject)
                .orElseGet(JsonObject::new);
    }

    private void write(JsonObject sets) {
        LocalSettings.instance.set(settingsKey, sets);
    }
}
