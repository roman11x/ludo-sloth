package View.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import View.game.BoardView.BoardSquare;
import View.game.BoardView.GridStep;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;

/** Watches Master Sloth on a real game screen (opt in with {@code -Dsloth.fx.tests=true}). */
@Timeout(30)
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class SlothUiTest {

    private static final int GRID = 15;

    private BoardView view;
    private Stage stage;

    @BeforeAll
    static void startJavaFx() {
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @BeforeEach
    void showGame() throws Exception {
        fx(() -> {
            view = new BoardView();
            view.showBoard(GRID, List.of(new BoardSquare(0, 0, "castle", "Red", null, null),
                    new BoardSquare(6, 10, "path", null, null, null), new BoardSquare(6, 11, "path", null, null, null)));
            view.showPiece("Red", 1, 6, 10);
            stage = new Stage();
            stage.setScene(new Scene(view.getRoot(), 1024, 700));
            stage.getScene().getStylesheets().add(BoardView.class.getResource("/View/ludo.css").toExternalForm());
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(stage::close);
    }

    @Test
    void kicksAPieceThatIsSentToItsCastleAndGoesBackToHisPlace() throws Exception {
        CompletableFuture<Void> finished = new CompletableFuture<>();
        fx(() -> {
            view.animatePiece("Red", 1, List.of(new GridStep(0, 0)), null);
            assertTrue(kicker().isVisible());
            assertFalse(figure().isVisible(), "He is in two places at once");
            figure().visibleProperty().addListener((obs, old, back) -> finished.complete(null));
        });
        Thread.sleep(200);
        fx(() -> {
            // The square he was sent from: column 10, row 6
            double cell = kicker().getParent().getLayoutBounds().getWidth() / GRID;
            assertTrue(kicker().getBoundsInParent().contains(10.5 * cell, 6.5 * cell));
        });
        finished.get(5, TimeUnit.SECONDS);
        fx(() -> assertFalse(kicker().isVisible()));
    }

    @Test
    void doesNotKickOnAnOrdinaryStep() throws Exception {
        fx(() -> {
            view.animatePiece("Red", 1, List.of(new GridStep(6, 11)), null);
            assertFalse(kicker().isVisible());
        });
    }

    @Test
    void saysAFactWhenAsked() throws Exception {
        fx(() -> {
            view.setFacts(() -> "Sweep the temple often.");
            Label bubble = (Label) view.getRoot().lookup(".sloth-bubble");
            assertFalse(bubble.isVisible());
            figure().fire();
            assertTrue(bubble.isVisible());
            assertEquals("Sweep the temple often.", bubble.getText());
        });
    }

    private Button figure() {
        return (Button) view.getRoot().lookup(".sloth");
    }

    private Node kicker() {
        return view.getRoot().lookup(".sloth-kick");
    }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable failure) {
                done.completeExceptionally(failure);
            }
        });
        done.get(10, TimeUnit.SECONDS);
    }
}
