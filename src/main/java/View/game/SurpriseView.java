package View.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntConsumer;

import View.material.MaterialButton;
import View.material.MaterialDialog;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * The surprise screen: after a piece lands on a surprise square, the player sees which of the six
 * events happened and, for "Opponent moves back", picks an opponent and one of their pieces.
 * <p>
 * It opens as a modal window over the game screen, so nothing on the game screen can be used
 * while it is open, and it cannot be dismissed back to the game without finishing; closing it
 * closes the game window, under that window's usual rules. Every event ends with Continue, which
 * closes the screen and then tells the caller. The screen decides nothing: the caller passes the
 * names, colours, eligible opponents and pieces, the roll and the actual distances as plain values.
 * The screen is never taller than the screen it is on: its body scrolls, and the outcome line and
 * Continue stay visible below it.
 * <p>
 * Colours are the words "Red", "Green", "Yellow" or "Blue" (any case) and are always shown as a
 * word next to their circle. Choices can also be made by key: an opponent with the number shown
 * in front of it, a piece with its own piece number. Holding a key makes one choice; it counts
 * again only after it is released.
 */
public class SurpriseView {

    private static final double WIDTH = 520;
    private static final double MIN_SCROLL_HEIGHT = 120;
    private static final double SCREEN_MARGIN = 12;
    private static final Set<String> COLOURS = Set.of("red", "green", "yellow", "blue");
    private static final int MAX_OPPONENTS = 3;
    private static final int MAX_PIECE = 4;
    private static final int BACK_THREE = 3;

    private final VBox content = new VBox(14);
    private final ScrollPane scroll = new ScrollPane();
    private final Label playerLine = new Label();
    private final Label title = new Label();
    private final VBox body = new VBox(10);
    private final Label status = new Label();
    private final Button continueButton = new MaterialButton("Continue", "ludo-button-primary", "ludo-button-compact");
    private final SlothGift gift = new SlothGift();
    private final Map<Integer, Button> numberedOptions = new HashMap<>(); // number key -> choice
    private final Set<KeyCode> heldKeys = new HashSet<>();
    private Stage stage;
    private Runnable continueAction;

    /** Builds the surprise dialog; it opens when an event is shown. */
    public SurpriseView() {
        Label tag = new Label("SURPRISE");
        tag.getStyleClass().add("ludo-tag");
        tag.setMinWidth(Region.USE_PREF_SIZE);
        playerLine.getStyleClass().add("surprise-player");
        playerLine.setWrapText(true);
        HBox header = new HBox(12, tag, playerLine);
        header.setAlignment(Pos.CENTER_LEFT);

        title.getStyleClass().add("surprise-title");
        title.setWrapText(true);

        // Event, choices and roll scroll when they do not fit the screen
        VBox scrolled = new VBox(14, header, title, body);
        scroll.setContent(scrolled);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setMinHeight(MIN_SCROLL_HEIGHT);
        // Plain white, without a frame of its own (the Setup screen's scroll style)
        scroll.getStyleClass().add("ludo-setup-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // The outcome and Continue stay below the scrolled part, always visible
        status.getStyleClass().add("surprise-status");
        status.setWrapText(true);
        status.setMaxWidth(Double.MAX_VALUE);
        status.managedProperty().bind(status.visibleProperty());
        continueButton.setDefaultButton(true);
        continueButton.managedProperty().bind(continueButton.visibleProperty());
        continueButton.setOnAction(event -> finish());
        BorderPane bottomRow = new BorderPane();
        bottomRow.setLeft(gift);
        bottomRow.setRight(continueButton);
        BorderPane.setAlignment(continueButton, Pos.BOTTOM_RIGHT);

        content.getChildren().addAll(scroll, status, bottomRow);
        content.getStyleClass().add("surprise-dialog");
        content.setMinWidth(WIDTH);
        content.setPrefWidth(WIDTH);
        content.setMaxWidth(WIDTH);
    }

    /**
     * Event 1, Straight to Finish: names the piece that goes to Finish.
     *
     * @param onContinue called after Continue has closed the screen
     */
    public void showStraightToFinish(Parent gameScreen, String playerName, String pieceColour, int pieceNumber,
                                     Runnable onContinue) {
        String piece = pieceName(pieceColour, pieceNumber);
        announce(gameScreen, playerName, "Straight to Finish",
                pieceLine(pieceColour, "The " + piece + " goes straight to Finish."), onContinue);
    }

    /**
     * Event 3, Back to Castle: names the piece that goes back to its Castle.
     *
     * @param onContinue called after Continue has closed the screen
     */
    public void showBackToCastle(Parent gameScreen, String playerName, String pieceColour, int pieceNumber,
                                 Runnable onContinue) {
        String piece = pieceName(pieceColour, pieceNumber);
        announce(gameScreen, playerName, "Back to Castle",
                pieceLine(pieceColour, "The " + piece + " goes back to its Castle."), onContinue);
    }

    /**
     * Event 4, Back 3 squares: names the piece and how far it really moves back. A backward move
     * stops at the piece's own Start Square, so this can be fewer than 3.
     *
     * @param squaresBack the squares the piece actually moves back, as the game decided it: 0–3
     * @param onContinue  called after Continue has closed the screen
     * @throws IllegalArgumentException if {@code squaresBack} is not 0–3, or another value is invalid
     */
    public void showBackThreeSquares(Parent gameScreen, String playerName, String pieceColour, int pieceNumber,
                                     int squaresBack, Runnable onContinue) {
        String piece = pieceName(pieceColour, pieceNumber);
        if (squaresBack < 0 || squaresBack > BACK_THREE) {
            throw new IllegalArgumentException("Squares back must be 0–" + BACK_THREE);
        }
        String sentence;
        if (squaresBack == BACK_THREE) {
            sentence = "The " + piece + " moves back 3 squares.";
        } else if (squaresBack == 0) {
            sentence = "The " + piece + " cannot move back under the current movement rules.";
        } else {
            sentence = "The " + piece + " moves back " + squares(squaresBack)
                    + ", stopping at its Start Square or before a blocking square.";
        }
        announce(gameScreen, playerName, "Back 3 squares", pieceLine(pieceColour, sentence), onContinue);
    }

    /**
     * Event 5, Lose next turn: names the player whose next turn is skipped.
     *
     * @param onContinue called after Continue has closed the screen
     */
    public void showLoseNextTurn(Parent gameScreen, String playerName, Runnable onContinue) {
        requireText(playerName, "player name");
        announce(gameScreen, playerName, "Lose next turn",
                text(playerName + " loses their next turn: it will be skipped."), onContinue);
    }

    /**
     * Event 6, Extra turn with UltraBoost: the player rolls again now, with the Standard die and
     * the UltraBoost die.
     *
     * @param onContinue called after Continue has closed the screen
     */
    public void showExtraTurnWithUltraBoost(Parent gameScreen, String playerName, Runnable onContinue) {
        requireText(playerName, "player name");
        Label dice = new Label("Standard die 1–6 + UltraBoost die 1–6");
        dice.getStyleClass().add("results-tag-outline");
        dice.setWrapText(true);
        announce(gameScreen, playerName, "Extra turn with UltraBoost",
                new VBox(8, text(playerName + " rolls again now, with the Standard die and the UltraBoost die."), dice),
                onContinue);
    }

    /**
     * Event 2, Opponent moves back, first stage: the player picks an opponent (SPC-002). A roll of 0
     * means the die is rolled after the choice; a positive roll is reused when choosing again.
     */
    public void showOpponentSelection(Parent gameScreen, String playerName, List<String> names,
                                      List<String> colours, int roll, IntConsumer onChoose) {
        if (names == null || names.isEmpty() || names.size() > MAX_OPPONENTS
                || colours == null || names.size() != colours.size() || roll < 0 || roll > 6) {
            throw new IllegalArgumentException("Invalid opponent choices");
        }
        VBox options = new VBox(8);
        Map<Integer, Button> keys = new HashMap<>();
        List<Button> buttons = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            int index = i;
            requireText(names.get(i), "opponent name");
            requireColour(colours.get(i));
            Button button = optionButton(i + 1, colours.get(i), names.get(i) + " (" + colours.get(i) + ")");
            button.setOnAction(event -> {
                buttons.forEach(b -> b.setDisable(true));
                onChoose.accept(index);
            });
            buttons.add(button);
            keys.put(i + 1, button);
            options.getChildren().add(button);
        }
        String message = roll == 0 ? "Choose an opponent. The Standard die is rolled only after your choice."
                : "Standard die: " + roll + ". That opponent has no legal piece. Choose another opponent using the same roll.";
        open(gameScreen, playerName, "Opponent moves back", new VBox(10, text(message), options));
        setNumberedOptions(keys);
    }

    /**
     * Event 2, second stage: the player picks one of that opponent's pieces. The caller supplies the
     * distances; Continue submits exactly one piece.
     */
    public void showOpponentPieces(Parent gameScreen, String playerName, String opponentName, String colour,
                                   int roll, Map<Integer, Integer> moves, IntConsumer onChoose) {
        requireText(opponentName, "opponent name");
        requireColour(colour);
        if (roll < 1 || roll > 6 || moves == null || moves.isEmpty()) {
            throw new IllegalArgumentException("Need a roll and at least one legal piece");
        }
        VBox options = new VBox(8);
        Map<Integer, Button> keys = new HashMap<>();
        List<Button> buttons = new ArrayList<>();
        for (var entry : new TreeMap<>(moves).entrySet()) {
            int number = entry.getKey(), back = entry.getValue();
            if (number < 1 || number > MAX_PIECE || back < 1 || back > 3) {
                throw new IllegalArgumentException("Invalid backward piece choice");
            }
            Button button = optionButton(0, colour, pieceName(colour, number) + " · moves back " + squares(back));
            button.setOnAction(event -> {
                buttons.forEach(b -> b.setDisable(true));
                setNumberedOptions(Map.of());
                showStatus("Move " + opponentName + "'s " + pieceName(colour, number) + " back " + squares(back) + ".");
                offerContinue(() -> onChoose.accept(number));
            });
            buttons.add(button);
            keys.put(number, button);
            options.getChildren().add(button);
        }
        open(gameScreen, playerName, "Opponent moves back", new VBox(10,
                text("Standard die: " + roll + ". Choose one of " + opponentName + "'s legal pieces:"), options));
        setNumberedOptions(keys);
    }

    /**
     * Tells the player that no opponent can move back, so the event is cancelled (SPC-003).
     *
     * @param gameScreen the board screen the dialog opens over
     * @param playerName the player who landed on the surprise
     * @param roll the Standard die result that was rolled, 1 to 6
     * @param onContinue runs when Continue is clicked
     * @throws IllegalArgumentException if {@code roll} is not 1 to 6
     */
    public void showOpponentCancellation(Parent gameScreen, String playerName, int roll, Runnable onContinue) {
        if (roll < 1 || roll > 6) throw new IllegalArgumentException("Invalid Standard die result");
        announce(gameScreen, playerName, "Opponent moves back",
                text("Standard die: " + roll + ". No opponent has a piece that can move back. This event is cancelled."), onContinue);
    }

    /** Whether the screen is open. */
    public boolean isShowing() {
        return stage != null;
    }

    /** Closes the screen without calling the Continue action, e.g. when the game screen is left. */
    public void close() {
        if (stage != null) {
            Stage closing = stage;
            stage = null;
            closing.hide();
            // Frees the content for the next surprise's window
            closing.getScene().setRoot(new Region());
        }
    }

    private void announce(Parent gameScreen, String playerName, String eventTitle, Node message, Runnable onContinue) {
        open(gameScreen, playerName, eventTitle, message);
        offerContinue(onContinue);
    }

    /** Opens the window with an event's title and body; Continue stays hidden until the event is finished. */
    private void open(Parent gameScreen, String playerName, String eventTitle, Node eventBody) {
        if (stage != null) {
            throw new IllegalStateException("The surprise screen is already open");
        }
        Window owner = gameScreen == null || gameScreen.getScene() == null ? null : gameScreen.getScene().getWindow();
        if (owner == null || !owner.isShowing()) {
            throw new IllegalStateException("The game screen must be showing");
        }
        requireText(playerName, "player name");
        playerLine.setText(playerName + ", resolve this surprise");
        title.setText(eventTitle);
        body.getChildren().setAll(eventBody);
        status.setText("");
        status.setVisible(false);
        continueButton.setVisible(false);
        continueButton.setDisable(true);
        continueAction = null;
        setNumberedOptions(Map.of());
        heldKeys.clear();
        scroll.setVvalue(0);
        content.setAccessibleText("Surprise: " + eventTitle);

        stage = MaterialDialog.roundedStage(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Surprise: " + eventTitle);
        // The screen itself is never dismissed without finishing. Closing it (Alt+F4) means
        // quitting the game, so the request goes to the game window and follows its rules;
        // the game window's own close button is disabled while this modal screen is open.
        stage.setOnCloseRequest(event -> {
            event.consume();
            owner.fireEvent(new WindowEvent(owner, WindowEvent.WINDOW_CLOSE_REQUEST));
        });
        Scene scene = MaterialDialog.roundedScene(stage, content);
        scene.addEventFilter(KeyEvent.ANY, this::onKey);
        stage.setOnShown(event -> {
            resize();
            // Nothing that acts is focused at first, so a stray Space or Enter does nothing
            content.requestFocus();
        });
        gift.open();
        stage.show();
    }

    private void offerContinue(Runnable action) {
        continueAction = action;
        continueButton.setVisible(true);
        continueButton.setDisable(false);
        resize();
    }

    private void finish() {
        if (stage == null || continueButton.isDisable()) {
            return;
        }
        Runnable action = continueAction;
        close();
        if (action != null) {
            action.run();
        }
    }

    private void showStatus(String text) {
        status.setText(text);
        status.setVisible(true);
    }

    private void setNumberedOptions(Map<Integer, Button> options) {
        numberedOptions.clear();
        numberedOptions.putAll(options);
    }

    private void onKey(KeyEvent event) {
        KeyCode code = event.getCode();
        if (event.getEventType() == KeyEvent.KEY_RELEASED) {
            heldKeys.remove(code);
            return;
        }
        if (event.getEventType() != KeyEvent.KEY_PRESSED) {
            return;
        }
        // Auto-repeat while a key is held must not make further choices
        boolean repeat = !heldKeys.add(code);
        int number = switch (code) {
            case DIGIT1, NUMPAD1 -> 1;
            case DIGIT2, NUMPAD2 -> 2;
            case DIGIT3, NUMPAD3 -> 3;
            case DIGIT4, NUMPAD4 -> 4;
            default -> 0;
        };
        if (number != 0) {
            Button option = numberedOptions.get(number);
            if (!repeat && option != null && !option.isDisable()) {
                option.fire();
            }
            event.consume();
        } else if (code == KeyCode.ESCAPE || (repeat && (code == KeyCode.ENTER || code == KeyCode.SPACE))) {
            // Escape: nothing to cancel. A held Enter or Space must not press Continue on repeat.
            event.consume();
        }
    }

    /** Fits the content, but never wider than a narrow window or taller than the screen. */
    private void resize() {
        if (stage == null || !stage.isShowing()) {
            return;
        }
        Window owner = stage.getOwner();
        double dialogWidth = Math.min(WIDTH, Math.max(360, owner.getWidth() - 2 * SCREEN_MARGIN));
        content.setMinWidth(dialogWidth);
        content.setPrefWidth(dialogWidth);
        content.setMaxWidth(dialogWidth);
        double innerWidth = dialogWidth - 2 * 24 - 2 * 4;
        Node scrolled = scroll.getContent();
        // Newly added choices must have their styles before their height is measured
        content.applyCss();
        scroll.setPrefViewportHeight(scrolled.prefHeight(innerWidth));
        stage.sizeToScene();
        Rectangle2D area = Screen.getScreensForRectangle(owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight())
                .stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();
        double maxHeight = area.getHeight() - 2 * SCREEN_MARGIN;
        if (stage.getHeight() > maxHeight) {
            stage.setHeight(maxHeight);
        }
        double x = owner.getX() + (owner.getWidth() - stage.getWidth()) / 2;
        double y = owner.getY() + (owner.getHeight() - stage.getHeight()) / 2;
        stage.setX(Math.max(area.getMinX(), Math.min(x, area.getMaxX() - stage.getWidth())));
        stage.setY(Math.max(area.getMinY() + SCREEN_MARGIN, Math.min(y, area.getMaxY() - SCREEN_MARGIN - stage.getHeight())));
    }

    /**
     * A choice with the colour circle; the text always names the colour too. {@code keyNumber},
     * if not 0, is shown in front as the number key that picks it.
     */
    private static Button optionButton(int keyNumber, String colour, String label) {
        Button button = new Button((keyNumber == 0 ? "" : keyNumber + "   ") + label, colourCircle(colour));
        button.setContentDisplay(ContentDisplay.LEFT);
        button.setGraphicTextGap(10);
        button.setWrapText(true);
        button.getStyleClass().addAll("ludo-button", "surprise-option");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAccessibleText(label);
        return button;
    }

    private Node pieceLine(String colour, String sentence) {
        Label label = text(sentence);
        HBox.setHgrow(label, Priority.ALWAYS);
        HBox line = new HBox(10, colourCircle(colour), label);
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    private Label text(String sentence) {
        Label label = new Label(sentence);
        label.getStyleClass().add("surprise-text");
        label.setWrapText(true);
        // Track the dialog's actual width so wrapped text fits even when narrower than 520px
        label.setMinWidth(0);
        label.prefWidthProperty().bind(content.prefWidthProperty().subtract(2 * 24 + 2 * 4 + 40));
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    private static Circle colourCircle(String colour) {
        Circle circle = new Circle(9);
        circle.getStyleClass().addAll("player-circle", "player-" + requireColour(colour));
        return circle;
    }

    private static String pieceName(String colour, int number) {
        requireColour(colour);
        if (number < 1 || number > MAX_PIECE) {
            throw new IllegalArgumentException("Piece numbers must be 1–" + MAX_PIECE);
        }
        return colourWord(colour) + " piece " + number;
    }

    private static String colourWord(String colour) {
        String lower = requireColour(colour);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static String squares(int count) {
        return count + (count == 1 ? " square" : " squares");
    }

    /** Returns the colour in lower case, the form the circle styles use. */
    private static String requireColour(String colour) {
        String lower = colour == null ? "" : colour.strip().toLowerCase(Locale.ROOT);
        if (!COLOURS.contains(lower)) {
            throw new IllegalArgumentException("Colour must be Red, Green, Yellow or Blue, not " + colour);
        }
        return lower;
    }

    private static void requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("The " + what + " must not be empty");
        }
    }
}
