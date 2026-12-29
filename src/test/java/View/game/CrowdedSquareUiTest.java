package View.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.Desktop;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import View.game.BoardView.BoardSquare;
import View.game.BoardView.GridStep;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;

/**
 * The enlarged preview of a crowded square on a live board the size of the smallest window (opt in with
 * {@code -Dsloth.fx.tests=true}). Two squares, A and B, hold five pieces each.
 */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class CrowdedSquareUiTest {

    // What is left of the smallest window inside its borders and title bar
    private static final double SMALLEST_WIDTH = 484;
    private static final double SMALLEST_HEIGHT = 441;
    private static final long LONGER_THAN_THE_CLOSE_DELAY = 500;
    private static final long WAIT_SECONDS = 5;
    private static final int GRID = 19;
    private static final GridStep A = new GridStep(9, 2);
    private static final GridStep B = new GridStep(9, 16);
    private static final GridStep EMPTY = new GridStep(9, 9);
    private static final String PIECES_ON_A = "red1 green1 yellow1 blue1 red2";
    private static final String PIECES_ON_B = "red3 green2 yellow2 blue2 green3";

    private final List<String> chosen = new ArrayList<>();
    private BoardView view;
    private Stage stage;
    private Node boardArea;
    private Node preview;

    @BeforeEach
    void showBoard() throws Exception {
        try {
            CompletableFuture<Void> ready = new CompletableFuture<>();
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                ready.complete(null);
            });
            ready.get(15, TimeUnit.SECONDS);
        } catch (IllegalStateException alreadyRunning) {
            // JavaFX was started by an earlier test in the same JVM
        }
        fx(() -> {
            view = new BoardView();
            List<BoardSquare> squares = new ArrayList<>();
            for (int column = 0; column < GRID; column++) {
                squares.add(new BoardSquare(A.row(), column, "path", null, null, null));
            }
            view.showBoard(GRID, squares);
            place(A, PIECES_ON_A);
            place(B, PIECES_ON_B);
            view.setOnPieceChosen((colour, number) -> chosen.add(colour.toLowerCase() + number));
            // The board keeps this size even if the desktop gives the window another one, as tiling
            // desktops do; in a larger window fewer squares need the preview
            Region screen = (Region) view.getRoot();
            screen.setManaged(false);
            screen.resize(SMALLEST_WIDTH, SMALLEST_HEIGHT);
            Scene scene = new Scene(new Pane(screen), SMALLEST_WIDTH, SMALLEST_HEIGHT);
            scene.getStylesheets().add(BoardView.class.getResource("/View/ludo.css").toExternalForm());
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
            view.getRoot().applyCss();
            view.getRoot().layout();
            preview = view.getRoot().lookup(".crowded-preview");
            boardArea = preview.getParent();
            // Green 1 stands on A, green 2 and 3 on B
            view.setSelectablePieces("green", List.of(1, 2, 3));
            return null;
        });
        activateTestApplication();
    }

    @AfterEach
    void closeBoard() throws Exception {
        fx(() -> {
            stage.close();
            return null;
        });
    }

    @Test
    void keyboardFocusReplacesTheSquareUnderAStillMouse() throws Exception {
        whenFocused(() -> {
            moveMouseTo(A);
            assertEquals(PIECES_ON_A, shown());
            focus("Green piece 2");
            pressKey(KeyCode.TAB);
            assertEquals(PIECES_ON_B, shown(), "the mouse still rests on A");
        });
    }

    @Test
    void movingTheMouseReplacesTheFocusedSquare() throws Exception {
        whenFocused(() -> {
            focus("Green piece 2");
            pressKey(KeyCode.TAB);
            assertEquals(PIECES_ON_B, shown());
            moveMouseTo(A);
            assertEquals(PIECES_ON_A, shown(), "the focus is still on B");
        });
    }

    @Test
    void mouseCanEnterAndClickAPreviewOpenedByTheKeyboard() throws Exception {
        whenFocused(() -> {
            focus("Green piece 2");
            pressKey(KeyCode.TAB);
            // From the dice panel, over the board, to the preview
            fireMouse(view.getDiceView().getRoot(), MouseEvent.MOUSE_MOVED, new Point2D(5, 5));
            assertEquals(PIECES_ON_B, shown());
        });
        Thread.sleep(LONGER_THAN_THE_CLOSE_DELAY);
        whenFocused(() -> {
            assertEquals(PIECES_ON_B, shown(), "the mouse has not reached the board yet");
            moveMouseTo(EMPTY);
            assertEquals(PIECES_ON_B, shown());
            fireMouse(preview, MouseEvent.MOUSE_MOVED, new Point2D(20, 20));
        });
        Thread.sleep(LONGER_THAN_THE_CLOSE_DELAY);
        fx(() -> {
            assertEquals(PIECES_ON_B, shown(), "the mouse rests on the preview");
            click("green3");
            assertEquals(List.of("green3"), chosen);
            assertFalse(preview.isVisible());
            return null;
        });
    }

    @Test
    void previewOpenedByTheKeyboardClosesWhenTheMouseStaysElsewhereOnTheBoard() throws Exception {
        whenFocused(() -> {
            focus("Green piece 2");
            pressKey(KeyCode.TAB);
            moveMouseTo(EMPTY);
        });
        Thread.sleep(LONGER_THAN_THE_CLOSE_DELAY);
        whenFocused(() -> {
            assertFalse(preview.isVisible());
            pressKey(KeyCode.TAB);
            assertEquals(PIECES_ON_B, shown());
        });
    }

    @Test
    void afterAClickOutsideTheBoardFocusAloneDoesNotOpenThePreview() throws Exception {
        whenFocused(() -> {
            focus("Green piece 2");
            pressKey(KeyCode.TAB);
            assertEquals(PIECES_ON_B, shown());
            // Such as rolling with the mouse
            fireMouse(view.getDiceView().getRoot(), MouseEvent.MOUSE_PRESSED, new Point2D(5, 5));
            assertFalse(preview.isVisible());
            view.setSelectablePieces("green", List.of(1, 2, 3));
            assertFalse(preview.isVisible());
        });
    }

    @Test
    void keyboardFocusOnAnUncrowdedSquareClosesTheMousePreview() throws Exception {
        whenFocused(() -> {
            view.showPiece("green", 4, EMPTY.row(), EMPTY.column());
            view.setSelectablePieces("green", List.of(1, 4));
            moveMouseTo(A);
            assertEquals(PIECES_ON_A, shown());
            focus("Green piece 4");
            pressKey(KeyCode.TAB);
            assertFalse(preview.isVisible());
            moveMouseTo(A);
            assertEquals(PIECES_ON_A, shown());
        });
    }

    @Test
    void clickingAnEnlargedPieceChoosesThatPieceAndCloses() throws Exception {
        fx(() -> {
            for (String piece : List.of("green2", "green3")) {
                chosen.clear();
                moveMouseTo(B);
                click(piece);
                assertEquals(List.of(piece), chosen);
                assertFalse(preview.isVisible(), "the preview would hide the moving piece");
            }
            return null;
        });
    }

    @Test
    void unavailablePiecesCannotBeChosen() throws Exception {
        fx(() -> {
            moveMouseTo(B);
            for (String piece : List.of("red3", "yellow2", "blue2")) {
                click(piece);
            }
            assertEquals(List.of(), chosen);
            assertTrue(preview.isVisible());
            view.clearSelectablePieces();
            click("green2");
            assertEquals(List.of(), chosen, "no piece can move now");
            return null;
        });
    }

    @Test
    void choosingWithTheKeyboardClosesAndTheNextChoiceOpensAgain() throws Exception {
        whenFocused(() -> {
            focus("Green piece 1");
            pressKey(KeyCode.ENTER);
            assertEquals(List.of("green1"), chosen);
            assertFalse(preview.isVisible());
            // The same piece again, after an extra roll; it never lost the focus
            view.setSelectablePieces("green", List.of(1, 2));
            assertEquals(PIECES_ON_A, shown());
        });
    }

    @Test
    void previewStaysClosedAfterAMoveAndThenShowsWhoIsLeft() throws Exception {
        CompletableFuture<Void> arrived = new CompletableFuture<>();
        fx(() -> {
            moveMouseTo(A);
            view.animatePiece("green", 1, List.of(new GridStep(9, 3), new GridStep(9, 4)),
                    () -> arrived.complete(null));
            assertFalse(preview.isVisible());
            return null;
        });
        arrived.get(10, TimeUnit.SECONDS);
        fx(() -> {
            assertFalse(preview.isVisible());
            moveMouseTo(A);
            assertEquals("red1 yellow1 blue1 red2", shown());
            return null;
        });
    }

    private void place(GridStep square, String names) {
        for (String name : names.split(" ")) {
            view.showPiece(name.substring(0, name.length() - 1),
                    Integer.parseInt(name.substring(name.length() - 1)), square.row(), square.column());
        }
    }

    private void moveMouseTo(GridStep square) {
        double cell = boardArea.getLayoutBounds().getWidth() / GRID;
        fireMouse(boardArea, MouseEvent.MOUSE_MOVED,
                new Point2D((square.column() + 0.5) * cell, (square.row() + 0.5) * cell));
    }

    private void click(String piece) {
        Node node = enlarged().get(names().indexOf(piece));
        Bounds bounds = node.getLayoutBounds();
        fireMouse(node, MouseEvent.MOUSE_CLICKED, new Point2D(bounds.getCenterX(), bounds.getCenterY()));
    }

    private static void fireMouse(Node node, javafx.event.EventType<MouseEvent> type, Point2D point) {
        Point2D scene = node.localToScene(point);
        Event.fireEvent(node, new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(),
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, false, false, true, null));
    }

    private void focus(String accessibleName) {
        view.getRoot().lookupAll(".board-piece").stream()
                .filter(node -> node.getAccessibleText().startsWith(accessibleName))
                .findFirst().orElseThrow().requestFocus();
    }

    /** Presses a key on the focused piece. Tab is stopped there: only which device was used matters. */
    private void pressKey(KeyCode key) {
        Node focused = stage.getScene().getFocusOwner();
        focused.addEventHandler(KeyEvent.KEY_PRESSED, Event::consume);
        Event.fireEvent(focused, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
    }

    private String shown() {
        assertTrue(preview.isVisible(), "the preview should be open");
        return String.join(" ", names());
    }

    /** The enlarged pieces in order, such as "green2". */
    private List<String> names() {
        return enlarged().stream().map(piece -> {
            Text number = (Text) piece.lookup(".board-piece-number");
            String colour = number.getStyleClass().stream()
                    .filter(style -> style.startsWith("board-piece-number-")).findFirst().orElseThrow();
            return colour.substring("board-piece-number-".length()) + number.getText();
        }).collect(Collectors.toList());
    }

    private List<Node> enlarged() {
        return List.copyOf(preview.lookupAll(".crowded-preview-piece"));
    }

    /** A JavaFX focus request alone cannot activate an inactive macOS test process. */
    private static void activateTestApplication() {
        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
                desktop.requestForeground(true);
            }
        }
    }

    /**
     * Runs {@code steps} as soon as the test window has the system's focus, in the same JavaFX turn, so
     * that it cannot lose it between them. A piece has the keyboard focus only while its window does, and
     * the desktop may give that to another window, or give it late.
     */
    private void whenFocused(Runnable steps) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!fx(() -> {
            if (!stage.isFocused()) {
                stage.toFront();
                stage.requestFocus();
            }
            boolean focused = stage.isFocused();
            if (focused) {
                steps.run();
            }
            return focused;
        })) {
            if (System.nanoTime() > deadline) {
                fail("The test window did not get the system's focus within " + WAIT_SECONDS + " seconds");
            }
            if (!fx(stage::isFocused)) {
                activateTestApplication();
            }
            Thread.sleep(20);
        }
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(10, TimeUnit.SECONDS);
    }
}
