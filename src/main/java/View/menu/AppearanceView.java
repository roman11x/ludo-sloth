package View.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import View.material.MaterialButton;
import View.material.MaterialShapes;
import View.material.MaterialSwitch;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Skin;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.skin.ToggleButtonSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;

/**
 * Displays the Appearance screen: the palettes to choose from, each with a sample, and a switch for
 * the dark theme. Every choice is reported at once; there is no Save button. In a narrow window the
 * palettes stand two by two instead of in a row.
 */
public class AppearanceView {

    private static final double CONTENT_WIDTH = 520;
    private static final double GAP = 12;
    // Below this window width the palettes' names no longer fit in one row
    private static final double ROW_WIDTH = 568;

    private final ScrollPane root;
    private final ToggleGroup palettes = new ToggleGroup();
    private final List<PaletteOption> options = new ArrayList<>();
    private final GridPane optionGrid = new GridPane(GAP, 8);
    private final Label desktopMessage = new Label();
    private final MaterialSwitch darkSwitch = new MaterialSwitch("Dark theme");
    private final Label saveMessage = new Label("Your choice could not be saved. "
            + "It applies until you close the game.");
    private final VBox saveMessageBox = new VBox(saveMessage);
    private final Button backButton;
    private IntConsumer onPaletteChosen;
    private Consumer<Boolean> onDarkChanged;
    /** True while showSettings changes the selection, which is then not the player's choice. */
    private boolean showing;

    /** @param paletteNames the palettes' names, in the order they are shown */
    public AppearanceView(List<String> paletteNames) {
        Label title = new Label("Appearance");
        title.getStyleClass().add("ludo-screen-title");

        for (String name : paletteNames) {
            PaletteOption option = new PaletteOption(name);
            option.setToggleGroup(palettes);
            options.add(option);
        }
        optionGrid.getChildren().addAll(options);
        // The selection rather than each button's action, which the arrow keys do not trigger
        palettes.selectedToggleProperty().addListener((obs, old, chosen) -> {
            if (!showing && onPaletteChosen != null) {
                onPaletteChosen.accept(options.indexOf(chosen));
            }
        });
        desktopMessage.getStyleClass().add("ludo-hint");
        desktopMessage.setWrapText(true);
        desktopMessage.setMinHeight(Region.USE_PREF_SIZE);
        showDesktopMessage(null);
        VBox colours = new VBox(GAP, heading("Colours", "The players always keep their own colours."),
                optionGrid, desktopMessage);

        darkSwitch.setOnAction(event -> {
            if (onDarkChanged != null) {
                onDarkChanged.accept(darkSwitch.isSelected());
            }
        });
        VBox darkHeading = heading("Dark theme", "Easier on the eyes in a dark room.");
        // The words are part of the switch, as in other settings
        darkHeading.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                darkSwitch.fire();
            }
        });
        darkHeading.getStyleClass().add("setting-heading");
        HBox.setHgrow(darkHeading, Priority.ALWAYS);
        HBox darkRow = new HBox(16, darkHeading, darkSwitch);
        darkRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(colours, darkRow);
        card.getStyleClass().add("settings-card");

        saveMessage.getStyleClass().add("setup-message-text");
        saveMessage.setWrapText(true);
        saveMessage.setMinHeight(Region.USE_PREF_SIZE);
        saveMessageBox.getStyleClass().add("setup-messages");
        saveMessageBox.setMinHeight(Region.USE_PREF_SIZE);
        saveMessageBox.setAccessibleRole(AccessibleRole.TEXT);
        saveMessageBox.setAccessibleText(saveMessage.getText());
        setSaveFailed(false);

        backButton = new MaterialButton("Back to Main Menu", "ludo-button-secondary");
        HBox buttons = new HBox(backButton);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(title, card, saveMessageBox, buttons);
        content.setAlignment(Pos.CENTER);
        content.setMaxWidth(CONTENT_WIDTH);
        // Scroll in a low window instead of squeezing the button
        content.setMinHeight(Region.USE_PREF_SIZE);
        StackPane page = new StackPane(content);
        page.getStyleClass().add("ludo-setup-page");
        root = new ScrollPane(page);
        root.setFitToWidth(true);
        root.setFitToHeight(true);
        root.setFocusTraversable(false);
        root.getStyleClass().addAll("ludo-setup", "ludo-setup-scroll");

        BooleanBinding narrow = root.widthProperty().lessThan(ROW_WIDTH);
        // Two rows need the height that the spacing gives up
        content.spacingProperty().bind(Bindings.when(narrow).then(12).otherwise(16));
        card.spacingProperty().bind(Bindings.when(narrow).then(12).otherwise(20));
        narrow.addListener((obs, was, isNarrow) -> arrangeOptions(isNarrow));
        arrangeOptions(narrow.get());
        // The listener alone does not keep the binding alive
        root.getProperties().put("narrow", narrow);
    }

    private void arrangeOptions(boolean narrow) {
        int columns = narrow ? 2 : options.size();
        optionGrid.getColumnConstraints().clear();
        for (int column = 0; column < columns; column++) {
            ColumnConstraints equalPart = new ColumnConstraints();
            equalPart.setPercentWidth(100.0 / columns);
            optionGrid.getColumnConstraints().add(equalPart);
        }
        for (int i = 0; i < options.size(); i++) {
            GridPane.setConstraints(options.get(i), i % columns, i / columns);
            options.get(i).setWide(narrow);
        }
    }

    private static VBox heading(String text, String explanation) {
        Label heading = new Label(text);
        heading.getStyleClass().add("ludo-section-label");
        Label hint = new Label(explanation);
        hint.getStyleClass().add("ludo-hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        return new VBox(2, heading, hint);
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /**
     * Shows the settings in use. Does not report them as a choice.
     *
     * @param paletteIndex the chosen palette
     * @param dark         whether the dark theme is on
     * @param samples      each palette's hex colours by role name, for its sample; an empty map for one
     *                     whose colours are not known yet
     */
    public void showSettings(int paletteIndex, boolean dark, List<Map<String, String>> samples) {
        showing = true;
        palettes.selectToggle(options.get(paletteIndex));
        showing = false;
        darkSwitch.setSelected(dark);
        for (int i = 0; i < options.size(); i++) {
            options.get(i).showColours(samples.get(i));
        }
    }

    /** Shows a message under the palettes about the desktop's colours, or none if {@code null}. */
    public void showDesktopMessage(String message) {
        desktopMessage.setText(message);
        desktopMessage.setVisible(message != null);
        desktopMessage.setManaged(message != null);
    }

    /** Shows or hides the message that the last choice could not be saved. */
    public void setSaveFailed(boolean failed) {
        saveMessageBox.setVisible(failed);
        saveMessageBox.setManaged(failed);
    }

    /** Sets what happens when the player chooses a palette; it is given the palette's place in the list. */
    public void setOnPaletteChosen(IntConsumer action) {
        onPaletteChosen = action;
    }

    /** Sets what happens when the player switches the dark theme on ({@code true}) or off. */
    public void setOnDarkChanged(Consumer<Boolean> action) {
        onDarkChanged = action;
    }

    /**
     * Sets what happens when "Back to Main Menu" is pressed. {@code null} means nothing happens.
     */
    public void setOnBack(Runnable action) {
        backButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * A palette's name under or beside a small picture of the Main Menu in its colours; a radio button
     * underneath.
     */
    private static final class PaletteOption extends RadioButton {

        private static final double PADDING = 8;
        private static final double SIDE_SAMPLE_SIZE = 42;
        private static final double SIDE_ART_SCALE = 0.68;
        private static final double COOKIE_SIZE = 56;
        private static final PseudoClass WIDE = PseudoClass.getPseudoClass("wide");

        private final StackPane sample = new StackPane();
        private final Path cookie = MaterialShapes.cookie(12, COOKIE_SIZE);
        private final List<Circle> dots = new ArrayList<>();
        private final Region button = new Region();
        private final StackPane art = new StackPane();
        private final Text unknown = new Text("?");

        private PaletteOption(String name) {
            super(name);
            getStyleClass().setAll("palette-option");
            button.getStyleClass().add("palette-sample-button");
            cookie.getStyleClass().add("palette-sample-cookie");
            art.getChildren().add(cookie);
            for (int i = 0; i < 4; i++) {
                Circle dot = new Circle(COOKIE_SIZE * 0.095);
                dot.setTranslateX((i % 2 == 0 ? -1 : 1) * COOKIE_SIZE * 0.15);
                dot.setTranslateY((i < 2 ? -1 : 1) * COOKIE_SIZE * 0.15);
                dots.add(dot);
                art.getChildren().add(dot);
            }
            unknown.getStyleClass().add("palette-sample-unknown");
            art.getChildren().add(unknown);
            // In a group, the row takes the art as large as it is drawn
            HBox picture = new HBox(6, button, new Group(art));
            picture.setAlignment(Pos.CENTER);
            sample.getChildren().add(picture);
            sample.getStyleClass().add("palette-sample");
            setGraphic(sample);
            setPadding(new Insets(PADDING));
            // As wide as its column, whatever its name needs
            setPrefWidth(0);
            setMinSize(0, Region.USE_PREF_SIZE);
            setMaxWidth(Double.MAX_VALUE);
        }

        /** Puts the name beside the picture if there is room, which takes less height, or else under it. */
        private void setWide(boolean wide) {
            pseudoClassStateChanged(WIDE, wide);
            setContentDisplay(wide ? ContentDisplay.LEFT : ContentDisplay.TOP);
            button.setVisible(!wide);
            button.setManaged(!wide);
            art.setScaleX(wide ? SIDE_ART_SCALE : 1);
            art.setScaleY(wide ? SIDE_ART_SCALE : 1);
            if (wide) {
                sample.prefWidthProperty().unbind();
                sample.setPrefWidth(SIDE_SAMPLE_SIZE);
            } else {
                sample.prefWidthProperty().bind(widthProperty().subtract(2 * PADDING));
            }
            sample.setMinWidth(wide ? SIDE_SAMPLE_SIZE : 0);
        }

        /** These colours belong to the palette, not to the theme in use, so the stylesheet cannot name them. */
        private void showColours(Map<String, String> colours) {
            boolean known = !colours.isEmpty();
            unknown.setVisible(!known);
            dots.forEach(dot -> dot.setVisible(known));
            if (!known) {
                // As the stylesheet draws them, in the colours of the theme in use
                sample.setStyle(null);
                cookie.setStyle(null);
                button.setStyle(null);
                return;
            }
            sample.setStyle("-fx-background-color: " + colours.get("surface-container") + ";");
            cookie.setStyle("-fx-fill: " + colours.get("primary-container") + ";");
            dots.forEach(dot -> dot.setStyle("-fx-fill: " + colours.get("on-primary-container") + ";"));
            button.setStyle("-fx-background-color: " + colours.get("primary") + ";");
        }

        /** Drawn as a plain button, without the radio button's circle. */
        @Override
        protected Skin<?> createDefaultSkin() {
            return new ToggleButtonSkin(this);
        }
    }
}
