package Model.history;

import Model.Difficulty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PER-004: saving a completed game to a history file that already holds 10,000 records,
 * including the next-ID calculation, finishes within 1 second.
 */
class HistorySavePerformanceTest {
    private static final int EXISTING_RECORDS = 10_000;
    private static final int RUNS = 7;
    private static final long LIMIT_MS = 1_000;

    @Test
    void savingWithTenThousandExistingRecordsTakesLessThanOneSecond(@TempDir Path tempDir) throws IOException {
        Path template = tempDir.resolve("template").resolve("history.csv");
        writeHistory(template, EXISTING_RECORDS);
        GameRecord finished = new GameRecord(Difficulty.HARD, LocalDateTime.of(2026, 12, 13, 17, 0, 5),
                List.of("Maya", "Daniel", "Noa", "Omer"), Duration.ofMinutes(42).plusSeconds(7));

        // One unmeasured save first, so class loading and JIT warm-up are not counted
        saveTimedOnCopy(template, tempDir.resolve("warmup"), finished);
        long[] millis = new long[RUNS];
        for (int run = 0; run < RUNS; run++) {
            millis[run] = saveTimedOnCopy(template, tempDir.resolve("run" + run), finished);
        }
        long median = median(millis);
        System.out.println("PER-004 save with " + EXISTING_RECORDS + " records, ms per run: "
                + Arrays.toString(millis) + ", median " + median);

        assertTrue(median < LIMIT_MS, "median save took " + median + " ms");
    }

    @Test
    void theSavedRecordGetsTheNextIdAfterTenThousand(@TempDir Path tempDir) throws Exception {
        Path history = tempDir.resolve("history.csv");
        writeHistory(history, EXISTING_RECORDS);
        new HistoryWriter(history).saveRecord(new GameRecord(Difficulty.MEDIUM, LocalDateTime.of(2026, 12, 13, 9, 30),
                List.of("Maya", "Daniel"), Duration.ofMinutes(15)));

        List<GameRecord> records = new HistoryReader(history).readAll();
        assertEquals(EXISTING_RECORDS + 1, records.size());
        assertEquals(EXISTING_RECORDS + 1, records.stream().mapToInt(GameRecord::gameID).max().orElseThrow());
    }

    private static long saveTimedOnCopy(Path template, Path folder, GameRecord record) throws IOException {
        Files.createDirectories(folder);
        Path copy = Files.copy(template, folder.resolve("history.csv"));
        HistoryWriter writer = new HistoryWriter(copy);
        long start = System.nanoTime();
        writer.saveRecord(record);
        return (System.nanoTime() - start) / 1_000_000;
    }

    /** A history file in the real format: the header, then records 1 to {@code count} in ID order. */
    static void writeHistory(Path file, int count) throws IOException {
        new HistoryWriter(file).createFileIfNotExists();
        Difficulty[] levels = Difficulty.values();
        List<String> names = List.of("Maya", "Daniel", "Noa", "Omer");
        StringBuilder lines = new StringBuilder();
        LocalDateTime start = LocalDateTime.of(2024, 1, 1, 10, 0);
        for (int id = 1; id <= count; id++) {
            List<String> ranked = new ArrayList<>(names.subList(0, 2 + id % 3));
            lines.append(HistoryWriter.formatRecordForSaving(new GameRecord(id, levels[id % levels.length],
                    start.plusMinutes(37L * id), ranked, Duration.ofSeconds(300 + id % 3_000))));
        }
        Files.writeString(file, lines, java.nio.file.StandardOpenOption.APPEND);
    }

    static long median(long[] values) {
        long[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }
}
