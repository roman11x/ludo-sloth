package View.game;

import java.util.List;
import java.util.function.Function;

import javafx.animation.PauseTransition;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Shows the pieces of a crowded square enlarged beside it, when they are too small to read on the
 * board. It opens while the mouse is over the square, or while one of its pieces has the keyboard
 * focus: whichever of the two the player used last decides. A piece that can move can be clicked here as well as on the board.
 * <p>
 * It never covers the square itself, so a click aimed at a small piece still reaches that piece.
 */
final class CrowdedSquarePreview extends VBox {

    /** A square of the board grid. */
    record Cell(int row, int column) {
    }

    /**
     * A piece to show.
     *
     * @param colour     "red", "green", "yellow" or "blue"
     * @param diameter   its size on the board, in squares
     * @param selectable whether the player can choose it now
     * @param onChoose   run when it is clicked while selectable
     */
    record Piece(String colour, int number, double diameter, boolean selectable, boolean focused, Runnable onChoose) {
    }

    // Pieces drawn smaller than this on screen, in pixels, are shown enlarged
    static final double READABLE_DIAMETER = 12;

    private static final int COLUMNS = 4;
    private static final double PIECE_RADIUS = 16;
    private static final double PIECE_EDGE = 1.25;
    private static final double RING_RADIUS = 19;
    private static final double PIECE_SPACE = 42;
    // Time to cross from the square to the preview, or to pass a corner of it
    private static final Duration CLOSE_DELAY = Duration.millis(250);

    private final StackPane board;
    private final Function<Cell, List<Piece>> piecesAt;
    private final PauseTransition closing = new PauseTransition(CLOSE_DELAY);
    private int gridSize = 1;
    private Cell hovered;
    private Cell focused;
    private boolean usingKeyboard;
    private final EventHandler<KeyEvent> keyUsed = event -> useKeyboard();
    private final EventHandler<MouseEvent> mousePressed = this::pressedAnywhere;

    /**
     * @param board    the square area the board is drawn in; the preview is placed inside it
     * @param piecesAt the pieces standing on a square now, in the order they are drawn
     */
    CrowdedSquarePreview(StackPane board, Function<Cell, List<Piece>> piecesAt) {
        this.board = board;
        this.piecesAt = piecesAt;
        getStyleClass().add("crowded-preview");
        setAlignment(Pos.CENTER);
        setManaged(false);
        setVisible(false);

        closing.setOnFinished(event -> {
            hovered = null;
            refresh();
        });
        board.addEventFilter(MouseEvent.MOUSE_MOVED, event -> mouseAt(event.getX(), event.getY()));
        board.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> mouseAt(event.getX(), event.getY()));
        board.addEventHandler(MouseEvent.MOUSE_EXITED, event -> closing.play());
        board.widthProperty().addListener((obs, old, width) -> refresh());

        // Focus alone opens the preview only for a player who is using the keyboard
        board.sceneProperty().addListener((obs, old, scene) -> {
            if (old != null) {
                old.removeEventFilter(KeyEvent.KEY_PRESSED, keyUsed);
                old.removeEventFilter(MouseEvent.MOUSE_PRESSED, mousePressed);
            }
            if (scene != null) {
                scene.addEventFilter(KeyEvent.KEY_PRESSED, keyUsed);
                scene.addEventFilter(MouseEvent.MOUSE_PRESSED, mousePressed);
            }
        });
    }

    private void useKeyboard() {
        if (!usingKeyboard) {
            usingKeyboard = true;
            // The square under a resting mouse counts again only once the mouse moves
            hovered = null;
            closing.stop();
            refresh();
        }
    }

    /** Clicking outside the board, such as on Roll, also means the player is using the mouse. */
    private void pressedAnywhere(MouseEvent event) {
        if (usingKeyboard && !board.contains(board.sceneToLocal(event.getSceneX(), event.getSceneY()))) {
            usingKeyboard = false;
            refresh();
        }
    }

    void setGridSize(int gridSize) {
        this.gridSize = gridSize;
        hovered = null;
        focused = null;
        refresh();
    }

    /** Tells the preview which square's piece has the keyboard focus, or {@code null} for none. */
    void setFocused(Cell cell) {
        focused = cell;
        refresh();
    }

    /** Closes the preview until the mouse or the focus reaches a crowded square again. */
    void close() {
        closing.stop();
        hovered = null;
        focused = null;
        refresh();
    }

    private void mouseAt(double x, double y) {
        if (usingKeyboard) {
            usingKeyboard = false;
            // A preview opened by the focus stays for the usual delay, so the mouse can reach it
            hovered = isVisible() ? focused : null;
        }
        if (isVisible() && getBoundsInParent().contains(x, y)) {
            closing.stop();
            return;
        }
        double cellSize = board.getWidth() / gridSize;
        Cell cell = new Cell((int) (y / cellSize), (int) (x / cellSize));
        if (cell.equals(hovered)) {
            closing.stop();
        } else if (isNeeded(piecesAt.apply(cell), cellSize)) {
            closing.stop();
            hovered = cell;
            refresh();
        } else if (hovered != null && closing.getStatus() != PauseTransition.Status.RUNNING) {
            closing.playFromStart();
        }
    }

    /** Whether several pieces share a square and are drawn too small to read. */
    static boolean isNeeded(List<Piece> pieces, double cellSize) {
        return pieces.size() > 1 && pieces.get(0).diameter() * cellSize < READABLE_DIAMETER;
    }

    /** Shows the pieces as they are now, or closes the preview if they no longer need it. */
    void refresh() {
        Cell cell = usingKeyboard ? focused : hovered;
        double cellSize = board.getWidth() / gridSize;
        List<Piece> pieces = cell == null ? List.of() : piecesAt.apply(cell);
        if (!isNeeded(pieces, cellSize)) {
            hovered = null;
            setVisible(false);
            getChildren().clear();
            return;
        }
        getChildren().clear();
        for (int start = 0; start < pieces.size(); start += COLUMNS) {
            HBox line = new HBox();
            line.setAlignment(Pos.CENTER);
            pieces.subList(start, Math.min(start + COLUMNS, pieces.size()))
                    .forEach(piece -> line.getChildren().add(draw(piece)));
            getChildren().add(line);
        }
        setVisible(true);
        applyCss();
        double width = prefWidth(-1);
        double height = prefHeight(-1);
        double left = cell.column() * cellSize + (cellSize - width) / 2;
        resizeRelocate(Math.max(0, Math.min(board.getWidth() - width, left)),
                topFor(cell.row() * cellSize, cellSize, height), width, height);
    }

    /** Above the square and touching it, or below it when there is no room above. */
    static double topFor(double squareTop, double cellSize, double height) {
        return squareTop >= height ? squareTop - height : squareTop + cellSize;
    }

    private static StackPane draw(Piece piece) {
        Circle ring = new Circle(RING_RADIUS);
        ring.getStyleClass().add("board-piece-ring");
        ring.setVisible(piece.selectable());
        // As on the board: dashed when it can move, solid while it has the focus
        if (!piece.focused()) {
            ring.getStrokeDashArray().setAll(6.0, 4.0);
        }
        Circle edge = new Circle(PIECE_RADIUS);
        edge.getStyleClass().add("board-piece-edge");
        Circle disc = new Circle(PIECE_RADIUS - PIECE_EDGE);
        disc.getStyleClass().addAll("player-circle", "player-" + piece.colour());
        Text number = new Text(String.valueOf(piece.number()));
        number.getStyleClass().addAll("board-piece-number", "board-piece-number-" + piece.colour());
        StackPane node = new StackPane(ring, edge, disc, number);
        node.getStyleClass().add("crowded-preview-piece");
        node.setMinSize(PIECE_SPACE, PIECE_SPACE);
        if (piece.selectable()) {
            node.setCursor(Cursor.HAND);
            node.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY) {
                    piece.onChoose().run();
                }
            });
        }
        return node;
    }
}
