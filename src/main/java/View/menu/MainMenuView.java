package View.menu;

import View.material.MaterialButton;
import View.sound.SoundButton;
import javafx.beans.binding.Bindings;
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

    private static final double LOW_CARD = 440;

    private final StackPane root;
    private final Button startButton;
    private final Button historyButton;
    private final Button adminButton;
    private final Button appearanceButton;
    private final StackPane card;

    /** Builds the Main Menu screen. */
    public MainMenuView() {
        // Game name with the team name underneath
        Label title = new Label("Ludo");
        title.getStyleClass().add("ludo-title");
        Label subtitle = new Label("Team Sloth");
        subtitle.getStyleClass().add("ludo-subtitle");
        VBox titleBox = new VBox(title, subtitle);

        // Primary action first and largest, secondary action below it
        startButton = new MaterialButton("Start New Game", "ludo-button-primary");
        historyButton = new MaterialButton("Game History", "ludo-button-secondary");
        adminButton = new MaterialButton("Question Administration", "ludo-button-outlined");
        appearanceButton = new MaterialButton("Appearance", "ludo-button-outlined");
        VBox buttons = new VBox(startButton, historyButton, adminButton, appearanceButton);

        VBox content = new VBox(titleBox, buttons);
        content.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        MenuArtwork artwork = new MenuArtwork();
        card = new StackPane(artwork, content);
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
        // Closer together in a low window, so that everything stays inside the card
        content.spacingProperty().bind(Bindings.when(card.heightProperty().lessThan(LOW_CARD)).then(16).otherwise(32));
        buttons.spacingProperty().bind(Bindings.when(card.heightProperty().lessThan(LOW_CARD)).then(8).otherwise(12));
        root = new StackPane(card);
        root.getStyleClass().add("ludo-root");
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /** Puts the loudspeaker button in the top right corner. */
    public void addSoundButton(SoundButton button) {
        StackPane.setAlignment(button, Pos.TOP_RIGHT);
        StackPane.setMargin(button, new Insets(16));
        card.getChildren().add(button);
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

    /**
     * Sets what happens when "Appearance" is pressed. {@code null} means nothing happens.
     */
    public void setOnAppearance(Runnable action) {
        appearanceButton.setOnAction(action == null ? null : event -> action.run());
    }
}
