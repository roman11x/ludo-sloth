package View.menu;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Displays the main menu screen.
 */
public class MainMenuView {

    // Space between the card's left edge and the buttons, as a part of the card's width
    private static final double SIDE_SPACE = 0.09;

    private final StackPane root;
    private final Button startButton;
    private final Button historyButton;
    private final Button adminButton;

    /** Builds the Main Menu screen. */
    public MainMenuView() {
        // Game name with the team name underneath
        Label title = new Label("Ludo");
        title.getStyleClass().add("ludo-title");
        Label subtitle = new Label("Team Sloth");
        subtitle.getStyleClass().add("ludo-subtitle");
        VBox titleBox = new VBox(title, subtitle);

        // Primary action first and largest, secondary action below it
        startButton = new Button("Start New Game");
        startButton.getStyleClass().addAll("ludo-button", "ludo-button-primary");
        historyButton = new Button("Game History");
        historyButton.getStyleClass().addAll("ludo-button", "ludo-button-secondary");
        adminButton = new Button("Question Administration");
        adminButton.getStyleClass().addAll("ludo-button", "ludo-button-secondary");
        VBox buttons = new VBox(12, startButton, historyButton, adminButton);

        VBox content = new VBox(32, titleBox, buttons);
        content.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        MenuArtwork artwork = new MenuArtwork();
        StackPane card = new StackPane(artwork, content);
        card.getStyleClass().add("menu-card");
        card.setMinSize(0, 0);
        // On the left beside the artwork, or centred when the window is too narrow for both
        card.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            double width = newWidth.doubleValue();
            boolean wide = width >= MenuArtwork.WIDE_LAYOUT_WIDTH;
            StackPane.setAlignment(content, wide ? Pos.CENTER_LEFT : Pos.CENTER);
            StackPane.setMargin(content, wide ? new Insets(0, 0, 0, width * SIDE_SPACE) : Insets.EMPTY);
            titleBox.setAlignment(wide ? Pos.CENTER_LEFT : Pos.CENTER);
        });
        root = new StackPane(card);
        root.getStyleClass().add("ludo-root");
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /**
     * Sets what happens when "Start New Game" is pressed. {@code null} means nothing happens.
     */
    public void setOnStartNewGame(Runnable action) {
        startButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Sets what happens when "Game History" is pressed. {@code null} means nothing happens.
     */
    public void setOnGameHistory(Runnable action) {
        historyButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Sets what happens when "Question Administration" is pressed. {@code null} means nothing happens.
     */
    public void setOnQuestionAdministration(Runnable action) {
        adminButton.setOnAction(action == null ? null : event -> action.run());
    }
}
