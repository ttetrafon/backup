package com.ttetrafon.util;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Logs messages to the console, to a file and to listeners (the "Logs" tab).
 * Can be used from any thread.
 * Its limits are the {@link LogSetting}s. Messages logged before {@link #start}
 * are written to the file when it is created.
 */
public class Logger {

    public enum Level {
        INFO, WARN, ERROR
    }

    /** A logged message, with its text on a single line. */
    public record Message(LocalDateTime time, Level level, String text) {
        @Override
        public String toString() {
            return format(time, level, text);
        }
    }

    private static final DateTimeFormatter FILE_NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    /**
     * Matches the names made by {@link #startFile}, so that no other file is ever
     * deleted.
     */
    private static final Pattern LOG_FILE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}(_\\d+)?\\.log");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Deque<Message> recent = new ArrayDeque<>();
    private static final List<Consumer<Message>> listeners = new ArrayList<>();
    private static final StringBuilder beforeStart = new StringBuilder();

    private static Path directory;
    private static Path file;
    private static long fileBytes;
    private static boolean fileFailing;

    /** Starts a new log file in the directory, which is created if missing. */
    public static synchronized void start(Path logDirectory) {
        directory = logDirectory;
        FileHandler.createDirectory(directory); // if this fails, so does the write below, which is reported
        startFile();
        if (!beforeStart.isEmpty())
            writeToFile(beforeStart.toString());
        beforeStart.setLength(0);
        deleteOldFiles();
    }

    /**
     * Applies lowered limits to what is already kept: drops the oldest messages and
     * deletes the oldest files.
     * The file size is checked on the next write.
     */
    static synchronized void applySettings() {
        dropOldMessages();
        if (directory != null)
            deleteOldFiles();
    }

    public static void info(String message) {
        log(Level.INFO, message, null);
    }

    public static void warn(String message) {
        log(Level.WARN, message, null);
    }

    public static void error(String message) {
        log(Level.ERROR, message, null);
    }

    /**
     * Logs the message with the exception; its stack trace only goes to the console
     * and the file.
     */
    public static void error(String message, Throwable cause) {
        log(Level.ERROR, message + ": " + cause, cause);
    }

    /**
     * Calls the listener with every message from now on, on the thread that logs
     * it.
     *
     * @return the latest messages up to now, oldest first.
     */
    public static synchronized List<Message> listen(Consumer<Message> listener) {
        listeners.add(listener);
        return List.copyOf(recent);
    }

    private static synchronized void log(Level level, String message, Throwable cause) {
        LocalDateTime time = LocalDateTime.now();
        String text = format(time, level, message) + System.lineSeparator() + (cause == null ? "" : stackTrace(cause));

        (level == Level.INFO ? System.out : System.err).print(text);
        publish(time, level, message);
        if (directory == null)
            beforeStart.append(text);
        else
            writeToFile(text);
    }

    private static String format(LocalDateTime time, Level level, String text) {
        return time.format(TIMESTAMP) + " [" + level + "] " + text;
    }

    private static void publish(LocalDateTime time, Level level, String text) {
        Message message = new Message(time, level, text.replaceAll("\\R", " "));
        recent.addLast(message);
        dropOldMessages();
        listeners.forEach(listener -> listener.accept(message));
    }

    private static void dropOldMessages() {
        while (recent.size() > LogSetting.MAX_MESSAGES.get())
            recent.removeFirst();
    }

    /**
     * Failures are reported once, and not through {@link #log}, which would try to
     * write them to the file.
     */
    private static void writeToFile(String text) {
        long bytes = text.getBytes(StandardCharsets.UTF_8).length;
        boolean full = fileBytes > 0 && fileBytes + bytes > LogSetting.MAX_FILE_SIZE_MB.get() * 1024L * 1024L;
        if (full)
            startFile();

        Optional<String> failure = FileHandler.appendToFile(file, text);
        if (failure.isEmpty()) {
            fileBytes += bytes;
        } else if (!fileFailing) {
            LocalDateTime time = LocalDateTime.now();
            String message = "Failed to write log file '" + file + "': " + failure.get();
            System.err.println(format(time, Level.ERROR, message));
            publish(time, Level.ERROR, message);
        }
        fileFailing = failure.isPresent();
        if (full)
            deleteOldFiles();
    }

    /**
     * Chooses a file named after the current time that does not exist yet; the
     * first write creates it.
     */
    private static void startFile() {
        String name = LocalDateTime.now().format(FILE_NAME);
        file = directory.resolve(name + ".log");
        for (int i = 2; FileHandler.exists(file); i++) {
            file = directory.resolve(name + "_" + i + ".log");
        }
        fileBytes = 0;
    }

    /**
     * Keeps the latest log files, including the current one. Their names sort by
     * creation time.
     */
    private static void deleteOldFiles() {
        List<Path> older = FileHandler.listFiles(directory).stream()
                .filter(path -> LOG_FILE.matcher(path.getFileName().toString()).matches() && !path.equals(file))
                .sorted()
                .toList();
        older.stream().limit(Math.max(0, older.size() - (LogSetting.MAX_FILES.get() - 1)))
                .forEach(FileHandler::deleteFile);
    }

    private static String stackTrace(Throwable cause) {
        StringWriter text = new StringWriter();
        cause.printStackTrace(new PrintWriter(text, true));
        return text.toString();
    }
}
