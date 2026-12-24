package Controller.game;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import Model.history.GameRecord;
import Model.history.HistoryWriter;

/**
 * One game's pending save; retry file failures, but never repeat a successful save.
 * This is how a failed save can be retried (HIST-009) without writing the game twice (HIST-012).
 */
final class ResultSave {
    private final GameRecord record;
    private final HistoryWriter writer;
    private boolean saved;

    /**
     * @param record the finished game, without an ID yet
     * @param historyFile the history CSV to append to
     */
    ResultSave(GameRecord record, Path historyFile) {
        this.record = Objects.requireNonNull(record, "record");
        writer = new HistoryWriter(Objects.requireNonNull(historyFile, "historyFile"));
    }

    /** @return true once the record has been written */
    boolean isSaved() {
        return saved;
    }

    /**
     * Writes the record unless it was already written.
     *
     * @return true if the record is saved (now or earlier); false if writing failed, so the
     *         results screen can offer a retry
     */
    boolean save() {
        if (saved) return true;
        try {
            writer.saveRecord(record);
            saved = true;
            return true;
        } catch (IOException fileError) {
            return false;
        }
    }
}
