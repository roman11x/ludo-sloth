package View.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Objects;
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
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;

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
            // The board keeps this size even if the desktop gives the window another one
            Region screen = (Region) view.getRoot();
            screen.setManaged(false);
            screen.resize(1200, 700);
            stage = new Stage();
            stage.setScene(new Scene(new Pane(screen), 1200, 700));
            stage.getScene().getStylesheets().add(BoardView.class.getResource("/View/ludo.css").toExternalForm());
            stage.show();
            screen.applyCss();
            screen.layout();
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(stage::close);
    }

    @Test
    void hisFootHitsThePieceBeforeItLeaves() throws Exception {
        CompletableFuture<Void> hit = new CompletableFuture<>();
        CompletableFuture<Void> back = new CompletableFuture<>();
        fx(() -> {
            view.animatePiece("Red", 1, List.of(new GridStep(0, 0)), null);
            assertTrue(kicker().isVisible());
            assertFalse(figure().isVisible(), "He is in two places at once");
            piece().boundsInParentProperty().addListener((obs, old, moved) -> {
                if (!hit.isDone()) {
                    check(hit, () -> {
                        assertEquals(0, kicker().getTranslateX(), 1, "The piece left before the kick arrived");
                        double cell = kicker().getParent().getLayoutBounds().getWidth() / GRID;
                        Bounds kick = kicker().getBoundsInParent();
                        // Mirrored, because the square is in the right half of the board
                        assertEquals(10.5 * cell, kick.getMaxX() - SlothView.FOOT_X * kick.getWidth(), 1);
                        assertEquals(6.5 * cell, kick.getMinY() + SlothView.FOOT_Y * kick.getHeight(), 1);
                    });
                }
            });
            figure().visibleProperty().addListener((obs, old, visible) -> back.complete(null));
        });
        hit.get(5, TimeUnit.SECONDS);
        back.get(5, TimeUnit.SECONDS);
        fx(() -> assertFalse(kicker().isVisible()));
    }

    @Test
    void theKickWaitsWithThePiece() throws Exception {
        CompletableFuture<Void> arrived = new CompletableFuture<>();
        CompletableFuture<Void> back = new CompletableFuture<>();
        fx(() -> {
            figure().visibleProperty().addListener((obs, old, visible) -> {
                if (visible) {
                    back.complete(null);
                }
            });
            view.animatePiece("Red", 1, List.of(new GridStep(0, 0)), () -> arrived.complete(null));
            assertTrue(view.pauseAnimation());
        });
        // Longer than the whole kick
        Thread.sleep(1000);
        fx(() -> {
            assertTrue(kicker().isVisible());
            assertFalse(arrived.isDone());
            view.resumeAnimation();
        });
        arrived.get(5, TimeUnit.SECONDS);
        back.get(5, TimeUnit.SECONDS);
    }

    @Test
    void bowsToTheWinner() throws Exception {
        CompletableFuture<Void> bowed = new CompletableFuture<>();
        fx(() -> {
            ImageView picture = (ImageView) figure().getGraphic();
            picture.imageProperty().addListener((obs, old, image) -> {
                if (image.getUrl().endsWith("bow_5.png")) {
                    bowed.complete(null);
                }
            });
            view.showWinner("Maya", "Red");
        });
        bowed.get(5, TimeUnit.SECONDS);
    }

    @Test
    void doesNotKickOnAnOrdinaryStep() throws Exception {
        fx(() -> {
            view.animatePiece("Red", 1, List.of(new GridStep(6, 11)), null);
            assertFalse(kicker().isVisible());
        });
    }

    @Test
    void opensAGiftInTheSurpriseWindow() throws Exception {
        CompletableFuture<Void> opened = new CompletableFuture<>();
        SurpriseView[] surprise = new SurpriseView[1];
        fx(() -> {
            surprise[0] = new SurpriseView();
            surprise[0].showLoseNextTurn(view.getRoot(), "Maya", null);
            ImageView gift = (ImageView) Window.getWindows().stream()
                    .map(window -> window.getScene().lookup(".sloth-gift"))
                    .filter(Objects::nonNull).findFirst().orElseThrow();
            assertTrue(gift.getImage().getUrl().endsWith("gift_closed.png"));
            gift.imageProperty().addListener((obs, old, image) -> {
                if (image.getUrl().endsWith("gift_open.png")) {
                    opened.complete(null);
                }
            });
        });
        try {
            opened.get(5, TimeUnit.SECONDS);
        } finally {
            fx(surprise[0]::close);
        }
    }

    @Test
    void saysAFactUntilItIsClosed() throws Exception {
        fx(() -> {
            view.setFacts(() -> "Sweep the temple often.");
            Label bubble = (Label) view.getRoot().lookup(".sloth-bubble");
            assertFalse(bubble.isVisible());
            figure().fire();
            assertTrue(bubble.isVisible());
            assertEquals("Sweep the temple often.", bubble.getText());
            view.closeFact();
            assertFalse(bubble.isVisible());
        });
    }

    private Button figure() {
        return (Button) view.getRoot().lookup(".sloth");
    }

    private Node kicker() {
        return view.getRoot().lookup(".sloth-kick");
    }

    private Node piece() {
        return view.getRoot().lookup(".board-piece");
    }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> check(done, action));
        done.get(10, TimeUnit.SECONDS);
    }

    private static void check(CompletableFuture<Void> done, Runnable action) {
        try {
            action.run();
            done.complete(null);
        } catch (Throwable failure) {
            done.completeExceptionally(failure);
        }
    }
}
