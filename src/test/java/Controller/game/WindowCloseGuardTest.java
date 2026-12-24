package Controller.game;

import javafx.scene.layout.Pane;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class WindowCloseGuardTest {
    @Test
    void ordinaryScreensAllowClosingWithoutConfirmation() {
        assertTrue(WindowCloseGuard.canClose(new Pane()));
    }

    @Test
    void onlyCurrentScreensGuardControlsClosingAndReflectsLaterSaveSuccess() {
        Pane results = new Pane();
        Pane menu = new Pane();
        AtomicBoolean saved = new AtomicBoolean();
        AtomicInteger calls = new AtomicInteger();
        WindowCloseGuard.register(results, () -> { calls.incrementAndGet(); return saved.get(); });
        assertFalse(WindowCloseGuard.canClose(results));
        assertTrue(WindowCloseGuard.canClose(menu));
        assertEquals(1, calls.get());
        saved.set(true);
        assertTrue(WindowCloseGuard.canClose(results));
    }

    @Test
    void completedGameGuardPreservesTheActiveGameGuardUntilCompletion() {
        Pane board = new Pane();
        AtomicBoolean completed = new AtomicBoolean();
        AtomicBoolean saved = new AtomicBoolean();
        AtomicInteger activeConfirmations = new AtomicInteger();
        WindowCloseGuard.register(board, () -> { activeConfirmations.incrementAndGet(); return false; });
        WindowCloseGuard.registerWhen(board, completed::get, saved::get);

        assertFalse(WindowCloseGuard.canClose(board));
        assertEquals(1, activeConfirmations.get());
        completed.set(true);
        assertFalse(WindowCloseGuard.canClose(board));
        saved.set(true);
        assertTrue(WindowCloseGuard.canClose(board));
        assertEquals(1, activeConfirmations.get(), "Completed results must not ask to abandon an active game");
    }
}
