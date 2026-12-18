package com.serverlogs.playerlogger;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Пишет логи в папку сервера: player-logs/ГГГГ-ММ-ДД/<категория>.log.
 * Вся работа с диском идёт в отдельном потоке, чтобы сервер не лагал.
 * Папки дней, в которых все записи старше retentionHours, удаляются.
 */
public final class LogStore {
    public static final String CHESTS = "chests";
    public static final String KILLS = "kills";
    public static final String POSITIONS = "positions";
    public static final String EXPLOSIONS = "explosions";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    public record Entry(LocalDateTime time, String text) {}

    private final Path root;
    private final int retentionHours;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PlayLog-IO");
        t.setDaemon(true);
        return t;
    });

    // Используются только из потока io
    private final Map<String, BufferedWriter> writers = new HashMap<>();
    private LocalDate openDay;

    public LogStore(Path root, int retentionHours) {
        this.root = root;
        this.retentionHours = retentionHours;
    }

    public Path root() {
        return root;
    }

    public int retentionHours() {
        return retentionHours;
    }

    public void log(String category, String message) {
        LocalDateTime now = LocalDateTime.now();
        io.execute(() -> write(now, category, "[" + now.format(TIME) + "] " + message));
    }

    private void write(LocalDateTime now, String category, String line) {
        LocalDate day = now.toLocalDate();
        if (!day.equals(openDay)) {
            closeWriters();
            openDay = day;
        }
        try {
            BufferedWriter w = writers.get(category);
            if (w == null) {
                Path dir = root.resolve(day.toString());
                Files.createDirectories(dir);
                w = Files.newBufferedWriter(dir.resolve(category + ".log"), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                writers.put(category, w);
            }
            w.write(line);
            w.newLine();
            w.flush();
        } catch (IOException e) {
            PlayerLogger.LOGGER.error("Не удалось записать лог {}", category, e);
        }
    }

    private void closeWriters() {
        for (BufferedWriter w : writers.values()) {
            try {
                w.close();
            } catch (IOException ignored) {
            }
        }
        writers.clear();
    }

    // ---------- очистка ----------

    private Path lastClearFile() {
        return root.resolve("last-clear.txt");
    }

    /** Когда была последняя полная очистка (если файла нет — считаем, что сейчас). */
    private LocalDateTime readLastClear() {
        try {
            return LocalDateTime.parse(Files.readString(lastClearFile()).trim());
        } catch (Exception e) {
            LocalDateTime now = LocalDateTime.now();
            writeLastClear(now);
            return now;
        }
    }

    private void writeLastClear(LocalDateTime time) {
        try {
            Files.createDirectories(root);
            Files.writeString(lastClearFile(), time.withNano(0).toString());
        } catch (IOException e) {
            PlayerLogger.LOGGER.warn("Не удалось записать {}", lastClearFile(), e);
        }
    }

    /** Время следующей автоматической полной очистки. */
    public CompletableFuture<LocalDateTime> nextAutoClear() {
        return CompletableFuture.supplyAsync(() -> readLastClear().plusHours(retentionHours), io);
    }

    /** Удаляет ВСЕ логи и запускает отсчёт до следующей автоочистки заново. */
    public CompletableFuture<Integer> clearAll() {
        return CompletableFuture.supplyAsync(this::clearAllNow, io);
    }

    private int clearAllNow() {
        closeWriters();
        openDay = null;
        List<Path> days = listDays();
        for (Path dir : days) deleteRecursively(dir);
        writeLastClear(LocalDateTime.now());
        PlayerLogger.LOGGER.info("PlayLog: все логи удалены ({} дн.)", days.size());
        return days.size();
    }

    /**
     * Вызывается при запуске и раз в минуту.
     * fullWipe=true: раз в retentionHours удаляется всё сразу.
     * fullWipe=false: удаляются только записи старше retentionHours.
     */
    public void cleanup(boolean fullWipe) {
        if (fullWipe) {
            io.execute(() -> {
                if (!LocalDateTime.now().isBefore(readLastClear().plusHours(retentionHours))) clearAllNow();
            });
        } else {
            cleanupOld();
        }
    }

    /** Удаляет дни, все записи которых старше срока хранения. */
    private void cleanupOld() {
        io.execute(() -> {
            LocalDateTime border = LocalDateTime.now().minusHours(retentionHours);
            for (Path dir : listDays()) {
                LocalDate day = LocalDate.parse(dir.getFileName().toString());
                // последняя возможная запись дня — его конец
                if (day.plusDays(1).atStartOfDay().isBefore(border)) {
                    if (day.equals(openDay)) closeWriters();
                    deleteRecursively(dir);
                    PlayerLogger.LOGGER.info("Удалены старые логи за {}", day);
                }
            }
        });
    }

    /** Читает записи категории за всё хранимое время (от старых к новым). */
    public CompletableFuture<List<Entry>> read(String category, Predicate<Entry> filter) {
        return CompletableFuture.supplyAsync(() -> {
            List<Entry> result = new ArrayList<>();
            for (Path dir : listDays()) {
                LocalDate day = LocalDate.parse(dir.getFileName().toString());
                Path file = dir.resolve(category + ".log");
                if (!Files.isRegularFile(file)) continue;
                try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
                    lines.forEach(line -> {
                        Entry e = parse(day, line);
                        if (e != null && filter.test(e)) result.add(e);
                    });
                } catch (Exception e) {
                    PlayerLogger.LOGGER.warn("Не удалось прочитать {}", file, e);
                }
            }
            return result;
        }, io);
    }

    private static Entry parse(LocalDate day, String line) {
        if (line.length() < 11 || line.charAt(0) != '[' || line.charAt(9) != ']') return null;
        try {
            LocalTime t = LocalTime.parse(line.substring(1, 9), TIME);
            return new Entry(day.atTime(t), line.substring(11));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private List<Path> listDays() {
        List<Path> days = new ArrayList<>();
        if (!Files.isDirectory(root)) return days;
        try (Stream<Path> s = Files.list(root)) {
            s.filter(Files::isDirectory).filter(p -> {
                try {
                    LocalDate.parse(p.getFileName().toString());
                    return true;
                } catch (DateTimeParseException e) {
                    return false;
                }
            }).sorted().forEach(days::add);
        } catch (IOException e) {
            PlayerLogger.LOGGER.warn("Не удалось прочитать папку логов", e);
        }
        return days;
    }

    private static void deleteRecursively(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    PlayerLogger.LOGGER.warn("Не удалось удалить {}", p, e);
                }
            });
        } catch (IOException e) {
            PlayerLogger.LOGGER.warn("Не удалось удалить {}", dir, e);
        }
    }

    public void shutdown() {
        io.execute(this::closeWriters);
        io.shutdown();
        try {
            io.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
