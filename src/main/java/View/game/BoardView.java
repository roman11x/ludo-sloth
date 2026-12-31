package View.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import View.material.MaterialButton;
import View.material.MaterialDialog;
import View.sound.SoundButton;
import View.material.MaterialShapes;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Displays the game board screen.
 * <p>
 * The board is drawn from the squares given to {@link #showBoard(int, List)}, so any board the
 * game describes (Easy 15×15, Medium 17×17, Hard 19×19) is shown, special squares included. Squares are
 * addressed in board grid coordinates: row and column 0 to the grid size - 1, from the top-left
 * corner. Colours are named "Red", "Green", "Yellow" or "Blue" (any case).
 */
public class BoardView {

    /**
     * One square to draw, in board grid coordinates, as plain values.
     *
     * @param kind      "path", "protected", "start", "arrow", "home", "finish", "castle",
     *                  "question" or "surprise"
     * @param colour    the colour a start, arrow, home, finish or castle square belongs to;
     *                  {@code null} for the other kinds
     * @param level     "Easy", "Medium" or "Hard" for a question square; {@code null} otherwise
     * @param direction "up", "down", "left" or "right" for an arrow: the way that colour's pieces
     *                  turn there; {@code null} otherwise
     */
    public record BoardSquare(int row, int column, String kind, String colour, String level, String direction) {
        public BoardSquare {
            if (!KINDS.contains(kind)) {
                throw new IllegalArgumentException("Unknown square kind: " + kind);
            }
            if (COLOURED_KINDS.contains(kind)) {
                colourIndex(colour);
            } else if (colour != null) {
                throw new IllegalArgumentException("A " + kind + " square has no colour");
            }
            if (kind.equals("question") != (level != null) || (level != null && !LEVELS.contains(level))) {
                throw new IllegalArgumentException("A question square, and only one, has a level: Easy, Medium or Hard");
            }
            if (kind.equals("arrow") != (direction != null) || (direction != null && !DIRECTIONS.containsKey(direction))) {
                throw new IllegalArgumentException("An arrow, and only an arrow, has a direction: up, down, left or right");
            }
        }
    }

    /** Duration in milliseconds of each square step during piece movement (PER-003). */
    public static final int STEP_MILLIS = 200;

    /**
     * One square along a piece's movement path, in board grid coordinates (0 to gridSize - 1).
     */
    public record GridStep(int row, int column) {
    }

    private static final List<String> KINDS = List.of(
            "path", "protected", "start", "arrow", "home", "finish", "castle", "question", "surprise");
    private static final List<String> COLOURED_KINDS = List.of("start", "arrow", "home", "finish", "castle");
    // Squares of the playing path: drawn as a plain square first, then marked
    private static final List<String> PATH_KINDS = List.of("path", "protected", "start", "arrow", "question", "surprise");
    private static final List<String> LEVELS = List.of("Easy", "Medium", "Hard");
    // Arrow rotation for each direction; the arrow shape points right
    private static final Map<String, Double> DIRECTIONS = Map.of("right", 0.0, "down", 90.0, "left", 180.0, "up", -90.0);

    private static final double CELL = 40;
    // Space between a tile's edge and its square's, so the board's base shows between the tiles
    private static final double TILE_GAP = 1.5;
    private static final double FINISH_ARC = 28;
    private static final double QUESTION_BADGE_SIZE = 29;
    private static final int CASTLE_CELLS = 6;
    private static final double CASTLE_INSET = 30;
    // Set on the screen in a small or a large window; the stylesheet has the sizes for them
    private static final PseudoClass COMPACT = PseudoClass.getPseudoClass("compact");
    private static final PseudoClass LARGE = PseudoClass.getPseudoClass("large");
    private static final double TURN_CIRCLE_RADIUS = 9;
    private static final double LARGE_TURN_CIRCLE_RADIUS = 12;
    private static final String MAIN_MENU_TEXT = "Back to Main Menu";
    private static final double MIN_MESSAGE_HEIGHT = 40;

    // Index order everywhere: Red, Green, Yellow, Blue.
    private static final String[] COLOURS = {"red", "green", "yellow", "blue"};
    private static final String[] COLOUR_NAMES = {"Red", "Green", "Yellow", "Blue"};

    // Pieces: large in the Castle yard (2x2 below the name), smaller on squares, smaller still
    // when several share a square
    private static final double CASTLE_PIECE_RADIUS = 22;
    private static final double[] CASTLE_SLOT_X = {84, 156};
    private static final double[] CASTLE_SLOT_Y = {104, 176};
    private static final double SQUARE_PIECE_RADIUS = 15;
    // The dark edge of a piece and the light rim inside it, as parts of its radius, so small pieces
    // keep most of their colour
    private static final double PIECE_EDGE = 0.08;
    private static final double PIECE_RIM = 0.13;
    private static final double CASTLE_RING_GAP = 4;
    // A lone piece's ring, at its thickest (focused), still ends inside the square
    private static final double RING_GAP = 2.5;
    // Pieces sharing a square are drawn smaller, each with its selectable ring on its own edge, so
    // a piece, its outline and its ring stay inside its own part of the square:
    // two to four in a 2x2 grid, five to seven (allowed on protected and Start squares) in rows of
    // three with the last row centred.
    private static final double CROWDED_RING_WIDTH = 2;
    private static final double STACKED_PIECE_RADIUS = 8.5;
    private static final double STACK_OFFSET = 10;
    private static final long STACKED_FONT_SIZE = 8;
    private static final int DENSE_COLUMNS = 3;
    private static final double DENSE_SPACING = CELL / DENSE_COLUMNS;
    private static final double DENSE_RADIUS = 5.6;
    private static final long DENSE_FONT_SIZE = 8;

    private final BoardLayoutPane root;
    private final DiceView diceView = new DiceView();
    private final Button mainMenuButton = new MaterialButton(MAIN_MENU_TEXT, "ludo-button-secondary", "ludo-button-compact");
    private final HBox topBar = new HBox(12);
    private final Label turnLine = new Label();
    private final Circle turnCircle = new Circle(TURN_CIRCLE_RADIUS);
    private final Label turnColour = new Label();
    private final Label elapsedTime = new Label(formatElapsed(0));
    private final Label messagesHeading = text("Messages", "ludo-section-label");
    private final Label message = new Label();
    private final Pane pieceLayer = new Pane();
    private final StackPane boardHolder = new StackPane();
    private final SlothView sloth = new SlothView();
    private final CrowdedSquarePreview crowdedPreview = new CrowdedSquarePreview(boardHolder, this::piecesOn);
    // Per colour, from the squares shown: its Castle (null if the board has none) and that
    // Castle's top-left square {row, column}
    private final Castle[] castles = new Castle[COLOURS.length];
    private final int[][] castleOrigins = new int[COLOURS.length][];
    private final String[] playerNames = new String[COLOURS.length];
    private final Map<String, PieceNode> pieces = new LinkedHashMap<>();
    private BiConsumer<String, Integer> onPieceChosen;
    private double boardSize;
    private Transition pieceAnimation;
    private PieceNode movingNode;
    private int movingDestinationRow;
    private int movingDestinationColumn;

    /** Builds the game screen: turn line, board, dice panel and message line. Empty until {@code showBoard}. */
    public BoardView() {
        // Whose turn it is on the left, elapsed time on the right
        turnLine.getStyleClass().add("ludo-turn-line");
        // A long name gives way to the clock with "…"; the messages show it whole
        turnLine.setMinWidth(0);
        turnCircle.getStyleClass().add("player-circle");
        turnCircle.setVisible(false);
        turnColour.getStyleClass().add("ludo-summary-text");
        HBox turnColourRow = new HBox(6, turnCircle, turnColour);
        turnColourRow.setAlignment(Pos.CENTER_LEFT);
        turnColourRow.getStyleClass().add("turn-colour");
        turnColourRow.setMaxHeight(Region.USE_PREF_SIZE);
        // No empty pill before the first turn
        turnColourRow.visibleProperty().bind(turnCircle.visibleProperty());
        turnColourRow.setMinWidth(Region.USE_PREF_SIZE);
        HBox turnBox = new HBox(14, turnLine, turnColourRow);
        turnBox.setAlignment(Pos.CENTER_LEFT);

        elapsedTime.getStyleClass().add("ludo-elapsed-time");
        VBox elapsedBox = new VBox(text("Elapsed time", "ludo-hint"), elapsedTime);
        elapsedBox.setAlignment(Pos.CENTER_RIGHT);
        elapsedBox.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        topBar.getChildren().addAll(turnBox, spacer, elapsedBox);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.getStyleClass().add("game-bar");

        // The message line, beside or below the board
        message.getStyleClass().add("ludo-message");
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);
        // The whole message at its full wrapped height; if the side panel is ever too short for it,
        // it scrolls instead of being cut off with "…"
        ScrollPane messageScroll = new ScrollPane(message);
        messageScroll.setFitToWidth(true);
        messageScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        messageScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        messageScroll.setFocusTraversable(false);
        // No frame of its own; the viewport is opaque like the panel, so the text keeps the
        // same (LCD) smoothing it has outside a scroll pane
        messageScroll.getStyleClass().add("ludo-plain-scroll");
        // As tall as the message really is once laid out, so it shows whole whenever there is room
        messageScroll.prefViewportHeightProperty().bind(message.heightProperty());
        messageScroll.setMinViewportHeight(MIN_MESSAGE_HEIGHT);
        VBox messageBox = new VBox(6, messagesHeading, messageScroll);
        messagesHeading.managedProperty().bind(messagesHeading.visibleProperty());
        messageBox.getStyleClass().add("ludo-panel");
        mainMenuButton.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        mainMenuButton.setAccessibleText(MAIN_MENU_TEXT);
        mainMenuButton.setDisable(true);

        root = new BoardLayoutPane(topBar, boardHolder, (Region) diceView.getRoot(), messageBox, mainMenuButton,
                sloth, this::arranged);
        root.getStyleClass().addAll("ludo-setup", "ludo-board-screen");
    }

    /** Draws the parts around the board in the size that suits the arrangement. */
    private void arranged(BoardLayoutPane.Arrangement arrangement) {
        PanelSize size = arrangement.panelSize();
        root.pseudoClassStateChanged(COMPACT, size == PanelSize.COMPACT);
        root.pseudoClassStateChanged(LARGE, size == PanelSize.LARGE);
        diceView.setSize(size);
        turnCircle.setRadius(size == PanelSize.LARGE ? LARGE_TURN_CIRCLE_RADIUS : TURN_CIRCLE_RADIUS);
        messagesHeading.setVisible(size != PanelSize.COMPACT);
        mainMenuButton.setText(arrangement == BoardLayoutPane.Arrangement.SLIM ? "Main Menu" : MAIN_MENU_TEXT);
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /** Puts the loudspeaker button at the end of the bar above the board. */
    public void addSoundButton(SoundButton button) {
        topBar.getChildren().add(button);
    }

    /** @param facts gives what Master Sloth says each time the player clicks him */
    public void setFacts(Supplier<String> facts) {
        sloth.setFacts(facts);
    }

    /** Closes the fact Master Sloth is saying, if any. */
    public void closeFact() {
        sloth.closeBubble();
    }

    /**
     * Returns the dice area shown beside the board, so a controller can attach the roll action.
     */
    public DiceView getDiceView() {
        return diceView;
    }

    /**
     * @param action runs when Main Menu is clicked; null disables the button
     */
    public void setOnMainMenu(Runnable action) {
        mainMenuButton.setOnAction(action == null ? null : event -> action.run());
        mainMenuButton.setDisable(action == null);
    }

    /** Avoid leaving while an outstanding roll animation is resolving a move. */
    public void setMainMenuEnabled(boolean enabled) {
        mainMenuButton.setDisable(!enabled || mainMenuButton.getOnAction() == null);
    }

    /**
     * Asks whether to leave a game that is still running; it will not be saved (CMP-005).
     *
     * @return true if the player chose to leave
     */
    public boolean confirmLeaveGame() {
        ButtonType leave = new ButtonType("Leave game", ButtonBar.ButtonData.OK_DONE);
        ButtonType keep = new ButtonType("Keep playing", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "This game is still in progress. Leaving now will end it without saving a result.",
                leave, keep);
        alert.setTitle("Leave game");
        alert.setHeaderText("Leave the current game?");
        MaterialDialog.prepare(alert, root.getScene() == null ? null : root.getScene().getWindow());
        ((Button) alert.getDialogPane().lookupButton(leave)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(keep)).setDefaultButton(true);
        return alert.showAndWait().orElse(keep) == leave;
    }

    /**
     * Sets who plays: {@code colours.get(i)} belongs to {@code names.get(i)}. Each name is shown in
     * its colour's Castle; Castles of colours not listed are left empty with no name. Removes all
     * pieces, so call {@link #showPiece} afterwards for every piece.
     */
    public void showPlayers(List<String> colours, List<String> names) {
        if (colours.size() != names.size()) {
            throw new IllegalArgumentException("Each colour needs exactly one name");
        }
        stopAnimation();
        Arrays.fill(playerNames, null);
        for (int i = 0; i < colours.size(); i++) {
            playerNames[colourIndex(colours.get(i))] = names.get(i);
        }
        applyPlayerNames();
        pieces.clear();
        pieceLayer.getChildren().clear();
    }

    /**
     * Draws the board from these squares, replacing any board shown before; player names and
     * pieces already shown stay. Each square is drawn from its kind: plain path squares; a star
     * on a protected square; "#" on a coloured Start; an arrow in its colour on an Arrow, pointing in its
     * direction; solid Home Path squares; the Finish as one triangle per colour; a Castle for each
     * colour's castle squares; a question mark in the level's colour with the level's letter
     * (E, M or H); a gift on a surprise square.
     *
     * @param gridSize rows and columns of the board grid
     * @throws IllegalArgumentException if a square is outside the grid or listed twice
     */
    public void showBoard(int gridSize, List<BoardSquare> squares) {
        if (gridSize < 1) {
            throw new IllegalArgumentException("The board grid needs at least one square");
        }
        Map<String, BoardSquare> byPosition = new LinkedHashMap<>();
        for (BoardSquare square : squares) {
            if (square.row() < 0 || square.row() >= gridSize || square.column() < 0 || square.column() >= gridSize) {
                throw new IllegalArgumentException("Square outside the " + gridSize + "×" + gridSize + " grid: "
                        + square.row() + "," + square.column());
            }
            if (byPosition.put(square.row() + "," + square.column(), square) != null) {
                throw new IllegalArgumentException("Square listed twice: " + square.row() + "," + square.column());
            }
        }
        boardSize = gridSize * CELL;
        root.setGridSize(gridSize);
        crowdedPreview.setGridSize(gridSize);
        Pane board = buildBoard(List.copyOf(byPosition.values()));
        boardHolder.getChildren().setAll(new Group(board), sloth.kicker(), crowdedPreview);
        DoubleBinding scale = Bindings.createDoubleBinding(
                () -> Math.max(0.05, Math.min(boardHolder.getWidth(), boardHolder.getHeight()) / boardSize),
                boardHolder.widthProperty(), boardHolder.heightProperty());
        board.scaleXProperty().bind(scale);
        board.scaleYProperty().bind(scale);
        applyPlayerNames();
        layoutPieces();
    }

    private void applyPlayerNames() {
        for (int i = 0; i < castles.length; i++) {
            if (castles[i] != null) {
                castles[i].setName(playerNames[i]);
            }
        }
    }

    /**
     * Shows a piece on the square at {@code row}, {@code column}. A square inside a Castle shows
     * the piece in that Castle's yard, in the matching corner. Several pieces on one square are
     * drawn side by side.
     */
    public void showPiece(String colour, int number, int row, int column) {
        int colourIndex = colourIndex(colour);
        String key = pieceKey(colourIndex, number);
        PieceNode node = pieces.get(key);
        if (node != null && node == movingNode) {
            stopAnimation();
        }
        if (node == null) {
            node = new PieceNode(colourIndex, number);
            pieces.put(key, node);
            pieceLayer.getChildren().add(node);
        }
        node.row = row;
        node.column = column;
        layoutPieces();
    }

    /**
     * Moves a piece along {@code path} at {@value #STEP_MILLIS} ms per square, regardless of cause
     * or direction (PER-003), then runs {@code onFinished}. A single-square path is animated as one
     * {@value #STEP_MILLIS} ms relocation step without inventing intermediate squares.
     * A piece sent to a Castle leaves when Master Sloth's kick arrives.
     *
     * @param colour     "Red", "Green", "Yellow" or "Blue"
     * @param number     the piece number (1 to 4)
     * @param path       ordered grid squares visited after the departure square (non-empty)
     * @param onFinished called once after the piece has arrived on the final square (may be {@code null})
     */
    public void animatePiece(String colour, int number, List<GridStep> path, Runnable onFinished) {
        animatePiece(colour, number, path, step -> { }, onFinished);
    }

    /**
     * Like {@link #animatePiece(String, int, List, Runnable)}, and tells {@code onStep} whenever the
     * piece reaches a square: 0 for the first square of {@code path}. If the computer is too slow to
     * show every square, only the last one reached is reported.
     */
    public void animatePiece(String colour, int number, List<GridStep> path, IntConsumer onStep, Runnable onFinished) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("Movement path must contain at least one square");
        }
        stopAnimation();
        int colourIndex = colourIndex(colour);
        String key = pieceKey(colourIndex, number);
        PieceNode node = pieces.get(key);
        GridStep destination = path.getLast();
        if (node == null) {
            showPiece(colour, number, destination.row(), destination.column());
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }

        int steps = path.size();
        double[] xs = new double[steps + 1];
        double[] ys = new double[steps + 1];
        double[] radii = new double[steps + 1];
        if (node.getWidth() > 0 && node.getHeight() > 0) {
            xs[0] = node.getLayoutX() + node.getWidth() / 2;
            ys[0] = node.getLayoutY() + node.getHeight() / 2;
            radii[0] = node.disc.getRadius();
        } else {
            double[] startPoint = squareCentreAndRadius(node.row, node.column);
            xs[0] = startPoint[0];
            ys[0] = startPoint[1];
            radii[0] = startPoint[2];
        }
        for (int i = 0; i < steps; i++) {
            GridStep step = path.get(i);
            double[] point = squareCentreAndRadius(step.row(), step.column());
            xs[i + 1] = point[0];
            ys[i + 1] = point[1];
            radii[i + 1] = point[2];
        }

        int startRow = node.row;
        int startCol = node.column;
        crowdedPreview.close();
        movingNode = node;
        movingDestinationRow = destination.row();
        movingDestinationColumn = destination.column();
        node.toFront();
        layoutPieces();

        PieceNode target = node;
        List<GridStep> stepsCopy = List.copyOf(path);
        Transition transition = new Transition() {
            private int reachedSquares;

            {
                setCycleDuration(Duration.millis((double) STEP_MILLIS * steps));
                setInterpolator(Interpolator.LINEAR);
            }

            @Override
            protected void interpolate(double frac) {
                double progress = Math.max(0.0, Math.min(1.0, frac)) * steps;
                int seg = Math.min(steps - 1, (int) progress);
                double local = progress - seg;
                if (seg == 0 && local < 1.0) {
                    target.row = startRow;
                    target.column = startCol;
                } else {
                    GridStep reached = stepsCopy.get(Math.min(steps - 1, local >= 1.0 ? seg : Math.max(0, seg - 1)));
                    target.row = reached.row();
                    target.column = reached.column();
                }
                double x = xs[seg] + (xs[seg + 1] - xs[seg]) * local;
                double y = ys[seg] + (ys[seg + 1] - ys[seg]) * local;
                double r = radii[seg] + (radii[seg + 1] - radii[seg]) * local;
                double gap = Math.abs(r - CASTLE_PIECE_RADIUS) < 0.5 ? CASTLE_RING_GAP : RING_GAP;
                target.place(x, y, r, gap);
                if ((int) progress > reachedSquares) {
                    reachedSquares = (int) progress;
                    onStep.accept(reachedSquares - 1);
                }
            }
        };
        transition.setOnFinished(event -> {
            target.row = destination.row();
            target.column = destination.column();
            movingNode = null;
            pieceAnimation = null;
            layoutPieces();
            if (onFinished != null) {
                onFinished.run();
            }
        });
        if (castleAt(destination.row(), destination.column()) >= 0) {
            Point2D piece = boardHolder.sceneToLocal(pieceLayer.localToScene(xs[0], ys[0]));
            sloth.kick(piece.getX(), piece.getY(), boardHolder.getWidth());
            transition.setDelay(SlothView.KICK_ARRIVAL);
        }
        pieceAnimation = transition;
        transition.play();
    }

    /** Pauses a running piece movement while a modal leave-game confirmation is open. */
    public boolean pauseAnimation() {
        if (pieceAnimation == null || pieceAnimation.getStatus() != Animation.Status.RUNNING) {
            return false;
        }
        pieceAnimation.pause();
        sloth.pauseKick();
        return true;
    }

    /** Resumes a paused piece movement after the leave-game confirmation is cancelled. */
    public void resumeAnimation() {
        if (pieceAnimation != null && pieceAnimation.getStatus() == Animation.Status.PAUSED) {
            pieceAnimation.play();
            sloth.resumeKick();
        }
    }

    /** Stops any running piece movement without firing its completion callback. */
    public void stopAnimation() {
        if (pieceAnimation != null) {
            pieceAnimation.setOnFinished(null);
            pieceAnimation.stop();
            pieceAnimation = null;
        }
        if (movingNode != null) {
            movingNode.row = movingDestinationRow;
            movingNode.column = movingDestinationColumn;
            movingNode = null;
            layoutPieces();
        }
    }

    private double[] squareCentreAndRadius(int row, int column) {
        int castle = castleAt(row, column);
        if (castle >= 0) {
            int originRow = castleOrigins[castle][0];
            int originColumn = castleOrigins[castle][1];
            boolean right = column - originColumn >= CASTLE_CELLS / 2;
            boolean bottom = row - originRow >= CASTLE_CELLS / 2;
            return new double[]{
                    originColumn * CELL + CASTLE_SLOT_X[right ? 1 : 0],
                    originRow * CELL + CASTLE_SLOT_Y[bottom ? 1 : 0],
                    CASTLE_PIECE_RADIUS
            };
        }
        return new double[]{column * CELL + CELL / 2, row * CELL + CELL / 2, SQUARE_PIECE_RADIUS};
    }

    /**
     * Shows whose turn it is: "{name}'s turn" with the colour circle and name, a heavy outline and
     * a "TURN" tag on that colour's Castle; the other Castles are faded.
     */
    public void showTurn(String name, String colour) {
        showHeadline(name + "'s turn", colour, "TURN");
    }

    /**
     * Shows that the game is over: "{name} wins!" with the colour, and a "WINNER" tag on the
     * winner's Castle. Rolling is disabled.
     */
    public void showWinner(String name, String colour) {
        showHeadline(name + " wins!", colour, "WINNER");
        clearSelectablePieces();
        diceView.setRollEnabled(false);
        sloth.bow();
    }

    /**
     * Shows the elapsed game time as HH:MM:SS.
     */
    public void showElapsedTime(long seconds) {
        elapsedTime.setText(formatElapsed(seconds));
    }

    /**
     * Shows a message about the latest game event, replacing the previous one.
     */
    public void showMessage(String text) {
        message.setText(text == null ? "" : text);
    }

    /**
     * Highlights these pieces of {@code colour} and lets the player choose one of them by mouse
     * (click) or keyboard (Tab to it, then Enter or Space). All other pieces cannot be chosen.
     * Keyboard focus moves to the first of them.
     */
    public void setSelectablePieces(String colour, List<Integer> numbers) {
        clearSelectablePieces();
        int colourIndex = colourIndex(colour);
        PieceNode first = null;
        for (int number : numbers) {
            PieceNode node = pieces.get(pieceKey(colourIndex, number));
            if (node != null) {
                node.setSelectable(true);
                if (first == null) {
                    first = node;
                }
            }
        }
        crowdedPreview.refresh();
        if (first != null) {
            first.requestFocus();
            // Also when it already had the focus, which is then not reported again
            crowdedPreview.setFocused(new CrowdedSquarePreview.Cell(first.row, first.column));
        }
    }

    /**
     * Makes every piece unselectable again and removes the highlight.
     */
    public void clearSelectablePieces() {
        for (PieceNode node : pieces.values()) {
            node.setSelectable(false);
        }
        crowdedPreview.refresh();
    }

    /**
     * Sets what happens when the player chooses one of the selectable pieces: it receives the
     * piece's colour and number. {@code null} means choosing does nothing.
     */
    public void setOnPieceChosen(BiConsumer<String, Integer> action) {
        onPieceChosen = action;
    }

    private void showHeadline(String headline, String colour, String castleTag) {
        int colourIndex = colourIndex(colour);
        turnLine.setText(headline);
        turnCircle.getStyleClass().setAll("player-circle", "player-" + COLOURS[colourIndex]);
        turnCircle.setVisible(true);
        turnColour.setText(COLOUR_NAMES[colourIndex]);
        for (int i = 0; i < castles.length; i++) {
            if (castles[i] != null) {
                castles[i].setHighlighted(i == colourIndex, castleTag);
            }
        }
    }

    private void choose(PieceNode node) {
        if (node.selectable && onPieceChosen != null) {
            // It would hide the board while the piece moves
            crowdedPreview.close();
            onPieceChosen.accept(COLOUR_NAMES[node.colourIndex], node.number);
        }
    }

    /**
     * Places every piece: Castle pieces in their yard corner, other pieces centred on their square,
     * or side by side when they share it.
     */
    private void layoutPieces() {
        Map<String, List<PieceNode>> bySquare = new HashMap<>();
        for (PieceNode node : pieces.values()) {
            if (node == movingNode) {
                continue;
            }
            if (castleAt(node.row, node.column) < 0) {
                bySquare.computeIfAbsent(node.row + "," + node.column, k -> new ArrayList<>()).add(node);
            }
        }
        for (PieceNode node : pieces.values()) {
            if (node == movingNode) {
                continue;
            }
            int castle = castleAt(node.row, node.column);
            if (castle >= 0) {
                int originRow = castleOrigins[castle][0];
                int originColumn = castleOrigins[castle][1];
                boolean right = node.column - originColumn >= CASTLE_CELLS / 2;
                boolean bottom = node.row - originRow >= CASTLE_CELLS / 2;
                node.place(originColumn * CELL + CASTLE_SLOT_X[right ? 1 : 0],
                        originRow * CELL + CASTLE_SLOT_Y[bottom ? 1 : 0], CASTLE_PIECE_RADIUS, CASTLE_RING_GAP);
                continue;
            }
            List<PieceNode> together = bySquare.get(node.row + "," + node.column);
            double centreX = node.column * CELL + CELL / 2;
            double centreY = node.row * CELL + CELL / 2;
            int slot = together.indexOf(node);
            if (together.size() == 1) {
                node.place(centreX, centreY, SQUARE_PIECE_RADIUS, RING_GAP);
            } else if (together.size() <= 4) {
                double dx = (slot % 2 == 0 ? -1 : 1) * STACK_OFFSET;
                double dy = (slot < 2 ? -1 : 1) * STACK_OFFSET;
                node.placeCrowded(centreX + dx, centreY + dy, STACKED_PIECE_RADIUS, STACKED_FONT_SIZE);
            } else {
                int rows = (together.size() + DENSE_COLUMNS - 1) / DENSE_COLUMNS;
                int rowIndex = slot / DENSE_COLUMNS;
                int inRow = Math.min(DENSE_COLUMNS, together.size() - rowIndex * DENSE_COLUMNS);
                double dx = (slot % DENSE_COLUMNS - (inRow - 1) / 2.0) * DENSE_SPACING;
                double dy = (rowIndex - (rows - 1) / 2.0) * DENSE_SPACING;
                node.placeCrowded(centreX + dx, centreY + dy, DENSE_RADIUS, DENSE_FONT_SIZE);
            }
        }
        crowdedPreview.refresh();
    }

    /** The pieces standing on a path, Home Path or Finish square, for its enlarged preview. */
    private List<CrowdedSquarePreview.Piece> piecesOn(CrowdedSquarePreview.Cell cell) {
        if (castleAt(cell.row(), cell.column()) >= 0) {
            return List.of();
        }
        List<PieceNode> together = pieces.values().stream()
                .filter(node -> node != movingNode && node.row == cell.row() && node.column == cell.column())
                .toList();
        double radius = together.size() <= 1 ? SQUARE_PIECE_RADIUS
                : together.size() <= 4 ? STACKED_PIECE_RADIUS : DENSE_RADIUS;
        return together.stream()
                .map(node -> new CrowdedSquarePreview.Piece(COLOURS[node.colourIndex], node.number, 2 * radius / CELL,
                        node.selectable, node.isFocused(), () -> choose(node)))
                .toList();
    }

    /** Index of the Castle whose 6x6 region contains this square, or -1. */
    private int castleAt(int row, int column) {
        for (int i = 0; i < castleOrigins.length; i++) {
            if (castleOrigins[i] == null) {
                continue;
            }
            int r = row - castleOrigins[i][0];
            int c = column - castleOrigins[i][1];
            if (r >= 0 && r < CASTLE_CELLS && c >= 0 && c < CASTLE_CELLS) {
                return i;
            }
        }
        return -1;
    }

    private static int colourIndex(String colour) {
        for (int i = 0; i < COLOUR_NAMES.length; i++) {
            if (COLOUR_NAMES[i].equalsIgnoreCase(colour)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Unknown colour: " + colour);
    }

    private static String pieceKey(int colourIndex, int number) {
        return colourIndex + "-" + number;
    }

    private static String formatElapsed(long seconds) {
        long safe = Math.max(0, seconds);
        return String.format(Locale.ROOT, "%02d:%02d:%02d", safe / 3600, (safe / 60) % 60, safe % 60);
    }

    /**
     * Builds the board from its squares, in layers: path squares, Arrows and Home Paths, Castles,
     * the Finish, Starts, then the marks of protected, question and surprise squares. The pieces
     * go on top.
     */
    private Pane buildBoard(List<BoardSquare> squares) {
        Pane board = new Pane();
        board.setMinSize(boardSize, boardSize);
        board.setPrefSize(boardSize, boardSize);
        board.setMaxSize(boardSize, boardSize);
        board.setAccessibleText("Ludo board");
        // The board's own base colour, which shows between the tiles and under faded Castles
        board.getStyleClass().add("board-base");

        for (BoardSquare square : squares) {
            if (PATH_KINDS.contains(square.kind())) {
                board.getChildren().add(square(square.row(), square.column(),
                        square.kind().equals("surprise") ? "board-surprise" : "board-plain", "board-path"));
            }
        }
        for (BoardSquare square : squares) {
            int colour = square.colour() == null ? -1 : colourIndex(square.colour());
            if (square.kind().equals("arrow")) {
                board.getChildren().add(square(square.row(), square.column(),
                        "tint-" + COLOURS[colour], "board-home", "board-arrow-square"));
                board.getChildren().add(arrow(square.row(), square.column(), colour, square.direction()));
            } else if (square.kind().equals("home")) {
                board.getChildren().add(square(square.row(), square.column(), "player-" + COLOURS[colour], "board-home"));
            }
        }
        addCastles(board, squares);
        addFinish(board, squares);
        for (BoardSquare square : squares) {
            if (square.kind().equals("start")) {
                addStartSquare(board, square.row(), square.column(), colourIndex(square.colour()));
            }
        }
        Group marks = new Group();
        marks.setMouseTransparent(true);
        for (BoardSquare square : squares) {
            switch (square.kind()) {
                case "protected" -> marks.getChildren().add(star(square.row(), square.column()));
                case "question" -> marks.getChildren().add(questionMark(square.row(), square.column(), square.level()));
                case "surprise" -> marks.getChildren().add(gift(square.row(), square.column()));
                default -> { }
            }
        }
        board.getChildren().add(marks);

        pieceLayer.setPickOnBounds(false);
        board.getChildren().add(pieceLayer);
        return board;
    }

    /** One Castle per colour, covering the 6x6 region whose top-left is that colour's first castle square. */
    private void addCastles(Pane board, List<BoardSquare> squares) {
        Arrays.fill(castles, null);
        for (int colour = 0; colour < COLOURS.length; colour++) {
            castleOrigins[colour] = null;
        }
        for (BoardSquare square : squares) {
            if (square.kind().equals("castle")) {
                int colour = colourIndex(square.colour());
                int[] origin = castleOrigins[colour];
                castleOrigins[colour] = origin == null ? new int[]{square.row(), square.column()}
                        : new int[]{Math.min(origin[0], square.row()), Math.min(origin[1], square.column())};
            }
        }
        for (int colour = 0; colour < COLOURS.length; colour++) {
            if (castleOrigins[colour] != null) {
                castles[colour] = new Castle(colour, castleOrigins[colour][0], castleOrigins[colour][1]);
                board.getChildren().add(castles[colour].node);
            }
        }
    }

    private void addStartSquare(Pane board, int row, int col, int colour) {
        Rectangle tile = square(row, col, "player-" + COLOURS[colour], "board-start");
        Text mark = new Text("#");
        mark.getStyleClass().addAll("board-start-mark", "board-start-mark-" + COLOURS[colour]);
        StackPane cell = new StackPane(mark);
        cell.resizeRelocate(col * CELL, row * CELL, CELL, CELL);
        cell.setPrefSize(CELL, CELL);
        board.getChildren().addAll(tile, cell);
    }

    /**
     * The Finish: over the block that holds the finish squares, one triangle per colour, from the
     * side where that colour's finish square lies to the centre.
     */
    private static void addFinish(Pane board, List<BoardSquare> squares) {
        List<BoardSquare> finish = squares.stream().filter(square -> square.kind().equals("finish")).toList();
        if (finish.isEmpty()) {
            return;
        }
        int top = finish.stream().mapToInt(BoardSquare::row).min().orElseThrow();
        int bottom = finish.stream().mapToInt(BoardSquare::row).max().orElseThrow();
        int left = finish.stream().mapToInt(BoardSquare::column).min().orElseThrow();
        int right = finish.stream().mapToInt(BoardSquare::column).max().orElseThrow();
        double x1 = left * CELL;
        double x2 = (right + 1) * CELL;
        double y1 = top * CELL;
        double y2 = (bottom + 1) * CELL;
        double midX = (x1 + x2) / 2;
        double midY = (y1 + y2) / 2;
        Group triangles = new Group();
        Rectangle roundedBlock = new Rectangle(x1 + TILE_GAP, y1 + TILE_GAP,
                x2 - x1 - 2 * TILE_GAP, y2 - y1 - 2 * TILE_GAP);
        roundedBlock.setArcWidth(FINISH_ARC);
        roundedBlock.setArcHeight(FINISH_ARC);
        triangles.setClip(roundedBlock);
        board.getChildren().add(triangles);
        for (int colour = 0; colour < COLOURS.length; colour++) {
            for (BoardSquare square : finish) {
                if (colourIndex(square.colour()) != colour) {
                    continue;
                }
                double[] points;
                if (square.row() == bottom) {
                    points = new double[]{x1, y2, x2, y2, midX, midY};
                } else if (square.column() == left) {
                    points = new double[]{x1, y1, x1, y2, midX, midY};
                } else if (square.row() == top) {
                    points = new double[]{x1, y1, x2, y1, midX, midY};
                } else {
                    points = new double[]{x2, y1, x2, y2, midX, midY};
                }
                Polygon triangle = new Polygon(points);
                triangle.getStyleClass().addAll("board-finish", "player-" + COLOURS[colour]);
                triangles.getChildren().add(triangle);
            }
        }
    }

    private static Rectangle square(int row, int col, String... styleClasses) {
        Rectangle square = new Rectangle(col * CELL + TILE_GAP, row * CELL + TILE_GAP,
                CELL - 2 * TILE_GAP, CELL - 2 * TILE_GAP);
        square.getStyleClass().add("board-square");
        square.getStyleClass().addAll(styleClasses);
        return square;
    }

    /**
     * Arrow centred in the square, in its colour on a pale tile, pointing the way that colour's pieces turn.
     */
    private static Polygon arrow(int row, int col, int colour, String direction) {
        Polygon arrow = new Polygon(6, 13, 20, 13, 20, 6, 34, 20, 20, 34, 20, 27, 6, 27);
        arrow.getStyleClass().addAll("board-arrow", "player-" + COLOURS[colour]);
        arrow.setLayoutX(col * CELL);
        arrow.setLayoutY(row * CELL);
        arrow.setRotate(DIRECTIONS.get(direction));
        return arrow;
    }

    /**
     * A question mark in the level's colour on a pale badge, with the level's letter (E, M or H) in the
     * corner, so the level never depends on colour alone.
     */
    private static StackPane questionMark(int row, int col, String level) {
        Text mark = new Text("?");
        String levelClass = level.toLowerCase(Locale.ROOT);
        mark.getStyleClass().addAll("board-question", "board-question-" + levelClass);
        Path badge = MaterialShapes.cookie(9, QUESTION_BADGE_SIZE);
        badge.getStyleClass().add("board-question-badge-" + levelClass);
        StackPane badgeWithMark = new StackPane(badge, mark);
        badgeWithMark.setMaxSize(QUESTION_BADGE_SIZE, QUESTION_BADGE_SIZE);
        Text letter = new Text(level.substring(0, 1));
        letter.getStyleClass().add("board-question-level");
        StackPane cell = new StackPane(badgeWithMark, letter);
        StackPane.setAlignment(badgeWithMark, Pos.TOP_LEFT);
        StackPane.setMargin(badgeWithMark, new Insets(3, 0, 0, 3));
        StackPane.setAlignment(letter, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(letter, new Insets(0, 3.5, 2, 0));
        cell.setPrefSize(CELL, CELL);
        cell.resizeRelocate(col * CELL, row * CELL, CELL, CELL);
        cell.setAccessibleText(level + " question square");
        return cell;
    }

    /** A gift: a box with a ribbon down the middle and a bow on top. */
    private static Group gift(int row, int col) {
        double x = col * CELL;
        double y = row * CELL;
        Rectangle box = new Rectangle(x + 10, y + 18, 20, 14);
        Rectangle lid = new Rectangle(x + 8, y + 13, 24, 6);
        box.getStyleClass().add("board-gift");
        lid.getStyleClass().add("board-gift");
        Rectangle ribbon = new Rectangle(x + 18.5, y + 13, 3, 19);
        ribbon.getStyleClass().add("board-gift-ribbon");
        Circle bowLeft = new Circle(x + 16, y + 9.5, 3.5);
        Circle bowRight = new Circle(x + 24, y + 9.5, 3.5);
        bowLeft.getStyleClass().add("board-gift");
        bowRight.getStyleClass().add("board-gift");
        Group gift = new Group(bowLeft, bowRight, box, lid, ribbon);
        gift.setAccessibleText("Surprise square");
        return gift;
    }

    private static Polygon star(int row, int col) {
        Polygon star = new Polygon();
        double centreX = col * CELL + CELL / 2;
        double centreY = row * CELL + CELL / 2;
        for (int point = 0; point < 10; point++) {
            double radius = point % 2 == 0 ? 15 : 6.5;
            double angle = Math.toRadians(-90 + point * 36);
            star.getPoints().addAll(centreX + radius * Math.cos(angle), centreY + radius * Math.sin(angle));
        }
        star.getStyleClass().add("board-star");
        star.setMouseTransparent(true);
        return star;
    }

    private static Label text(String value, String styleClass) {
        Label label = new Label(value);
        label.getStyleClass().add(styleClass);
        return label;
    }

    /**
     * Castle corner: coloured frame and a plain yard with the player's name at the top. The
     * highlighted Castle gets a heavy outline and a tag; the frames of the others are faded.
     */
    private static final class Castle {

        private final int colourIndex;
        private final Group node;
        private final Label name = text("", "board-player-name");
        private final Label tag = text("", "board-turn-tag");
        private final Rectangle outline;
        private String playerName;

        private Castle(int colourIndex, int originRow, int originColumn) {
            this.colourIndex = colourIndex;
            double x = originColumn * CELL;
            double y = originRow * CELL;
            double size = CASTLE_CELLS * CELL;
            double yardSize = size - 2 * CASTLE_INSET;

            Rectangle frame = new Rectangle(x + TILE_GAP, y + TILE_GAP, size - 2 * TILE_GAP, size - 2 * TILE_GAP);
            frame.getStyleClass().addAll("board-castle-frame", "player-" + COLOURS[colourIndex]);
            Rectangle yard = new Rectangle(x + CASTLE_INSET, y + CASTLE_INSET, yardSize, yardSize);
            yard.getStyleClass().add("board-castle-yard");

            name.setMaxWidth(yardSize - 70);
            tag.setVisible(false);
            tag.setManaged(false);
            HBox nameRow = new HBox(6, name, tag);
            nameRow.setAlignment(Pos.CENTER);
            nameRow.setPrefSize(yardSize, 44);
            nameRow.relocate(x + CASTLE_INSET, y + CASTLE_INSET);

            outline = new Rectangle(x + TILE_GAP, y + TILE_GAP, size - 2 * TILE_GAP, size - 2 * TILE_GAP);
            outline.getStyleClass().add("board-castle-active");
            outline.setVisible(false);

            node = new Group(frame, yard, nameRow, outline);
            node.getStyleClass().addAll("board-castle", "board-castle-inactive");
            node.setMouseTransparent(true);
            setName(null);
        }

        /** {@code null} means this colour is not playing: no name is shown. */
        private void setName(String playerName) {
            this.playerName = playerName;
            name.setText(playerName == null ? "" : playerName);
            name.setVisible(playerName != null);
            setHighlighted(false, null);
        }

        private void setHighlighted(boolean highlighted, String tagText) {
            outline.setVisible(highlighted);
            tag.setText(highlighted && tagText != null ? tagText : "");
            tag.setVisible(highlighted && tagText != null);
            tag.setManaged(highlighted && tagText != null);
            node.getStyleClass().remove("board-castle-inactive");
            if (!highlighted) {
                node.getStyleClass().add("board-castle-inactive");
            }
            node.setAccessibleText((playerName == null ? "Empty" : playerName + "'s") + " Castle, "
                    + COLOUR_NAMES[colourIndex] + (highlighted && tagText != null ? ", " + tagText.toLowerCase(Locale.ROOT) : ""));
        }
    }

    /**
     * One numbered piece: a solid circle in its colour, with an edge. When selectable it gets a dashed ring
     * (solid and thicker while focused), a hand cursor, and responds to click, Enter and Space.
     */
    private final class PieceNode extends StackPane {

        private final int colourIndex;
        private final int number;
        private final Circle ring = new Circle();
        private final Circle edge = new Circle();
        private final Circle disc = new Circle();
        private final Text label;
        private int row;
        private int column;
        private boolean selectable;

        private PieceNode(int colourIndex, int number) {
            this.colourIndex = colourIndex;
            this.number = number;
            ring.getStyleClass().add("board-piece-ring");
            ring.setVisible(false);
            ring.setMouseTransparent(true);
            edge.getStyleClass().add("board-piece-edge");
            disc.getStyleClass().addAll("player-circle", "player-" + COLOURS[colourIndex]);
            label = new Text(String.valueOf(number));
            label.getStyleClass().addAll("board-piece-number", "board-piece-number-" + COLOURS[colourIndex]);
            getChildren().addAll(ring, edge, disc, label);
            getStyleClass().add("board-piece");
            setFocusTraversable(false);
            // Clicks count only on the piece's circles, not its square bounds, so neighbouring
            // pieces in a shared square never take each other's clicks
            setPickOnBounds(false);
            // Exact positions: pixel snapping would shift pieces by a fraction towards their neighbours
            setSnapToPixel(false);
            // Dashed ring while selectable, solid while focused, so focus is visible without colour
            focusedProperty().addListener((obs, was, focused) -> {
                updateRing();
                crowdedPreview.setFocused(focused ? new CrowdedSquarePreview.Cell(row, column) : null);
            });
            updateRing();
            setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY) {
                    choose(this);
                }
            });
            setOnKeyPressed(event -> {
                if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                    choose(this);
                    event.consume();
                }
            });
            updateAccessibleText();
        }

        /** A piece with its selectable ring drawn around it, a small gap outside its edge. */
        private void place(double centreX, double centreY, double radius, double ringGap) {
            getChildren().setAll(ring, edge, disc, label);
            ring.setStyle("");
            layOut(centreX, centreY, radius, radius + ringGap, Math.round(radius * 0.8));
        }

        /**
         * A smaller piece in a shared square: the selectable ring is drawn on the piece's own edge
         * (on top of it) so it never reaches a neighbouring piece.
         */
        private void placeCrowded(double centreX, double centreY, double radius, long fontSize) {
            getChildren().setAll(edge, disc, ring, label);
            ring.setStyle("-fx-stroke-width: " + CROWDED_RING_WIDTH + ";");
            layOut(centreX, centreY, radius, radius, fontSize);
        }

        private void layOut(double centreX, double centreY, double radius, double ringRadius, long fontSize) {
            edge.setRadius(radius);
            disc.setRadius(radius * (1 - PIECE_EDGE));
            disc.setStyle("-fx-stroke-width: " + radius * PIECE_RIM + ";");
            ring.setRadius(ringRadius);
            label.setStyle("-fx-font-size: " + fontSize + "px;");
            double size = 2 * (ringRadius + 3);
            setMinSize(size, size);
            setPrefSize(size, size);
            setMaxSize(size, size);
            resizeRelocate(centreX - size / 2, centreY - size / 2, size, size);
        }

        private void setSelectable(boolean selectable) {
            this.selectable = selectable;
            ring.setVisible(selectable);
            setFocusTraversable(selectable);
            getStyleClass().remove("board-piece-selectable");
            if (selectable) {
                getStyleClass().add("board-piece-selectable");
                toFront();
            }
            updateAccessibleText();
        }

        private void updateRing() {
            if (isFocused()) {
                ring.getStrokeDashArray().clear();
            } else {
                ring.getStrokeDashArray().setAll(6.0, 4.0);
            }
        }

        private void updateAccessibleText() {
            setAccessibleText(COLOUR_NAMES[colourIndex] + " piece " + number
                    + (selectable ? ", can move: press Enter to move it" : ""));
        }
    }
}
