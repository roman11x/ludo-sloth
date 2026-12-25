package View.admin;

import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Displays the Add / Edit Question form of Question Administration (UI-036, UI-037, ADM-005).
 * <p>
 * Holds only plain values: question text, four answer choices, the zero-based index of the
 * correct choice (or -1 if none is selected) and the difficulty name ("Easy", "Medium" or "Hard").
 * Reports Save and Cancel through callbacks without touching the Model.
 */
public class QuestionFormView {

    /**
     * Callback invoked when the administrator presses Save.
     */
    @FunctionalInterface
    public interface OnSave {
        /**
         * @param questionText the text entered for the question
         * @param choices      the four answer choice texts in display order
         * @param correctIndex zero-based index of the selected correct choice, or -1 if none is selected
         * @param difficulty   "Easy", "Medium" or "Hard", or {@code null} if none is selected
         */
        void save(String questionText, List<String> choices, int correctIndex, String difficulty);
    }

    private static final int CHOICE_COUNT = 4;
    private static final String[] DIFFICULTY_NAMES = {"Easy", "Medium", "Hard"};
    private static final double CONTENT_MAX_WIDTH = 660;

    private final ScrollPane root;
    private final Label title = new Label("Add Question");
    private final TextArea questionField = new TextArea();
    private final List<TextField> choiceFields = new ArrayList<>(CHOICE_COUNT);
    private final ToggleGroup correctGroup = new ToggleGroup();
    private final List<RadioButton> correctRadios = new ArrayList<>(CHOICE_COUNT);
    private final ToggleGroup difficultyGroup = new ToggleGroup();
    private final List<RadioButton> difficultyRadios = new ArrayList<>(DIFFICULTY_NAMES.length);
    private final Label errorText = new Label();
    private final HBox errorBox = new HBox(10);
    private final Button saveButton = new Button("Save");
    private final Button cancelButton = new Button("Cancel");
    private OnSave onSave;

    /** Builds the question form with empty fields and no error message. */
    public QuestionFormView() {
        title.getStyleClass().add("ludo-screen-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);

        Label questionLabel = new Label("Question text");
        questionLabel.getStyleClass().add("ludo-section-label");
        questionLabel.setLabelFor(questionField);
        questionField.getStyleClass().addAll("ludo-text-field", "admin-text-area");
        questionField.setWrapText(true);
        questionField.setPrefRowCount(3);
        questionField.setAccessibleText("Question text");
        VBox questionSection = new VBox(6, questionLabel, questionField);

        Label choicesLabel = new Label("Answer choices");
        choicesLabel.getStyleClass().add("ludo-section-label");
        Label choicesHint = new Label("Enter four distinct choices and select the circle next to the correct answer.");
        choicesHint.getStyleClass().add("ludo-hint");
        choicesHint.setWrapText(true);
        choicesHint.setMinHeight(Region.USE_PREF_SIZE);
        VBox choicesRows = new VBox(8);
        for (int i = 0; i < CHOICE_COUNT; i++) {
            int number = i + 1;
            RadioButton radio = new RadioButton(number + ".");
            radio.setToggleGroup(correctGroup);
            radio.setUserData(i);
            radio.getStyleClass().add("ludo-radio");
            radio.setMinWidth(Region.USE_PREF_SIZE);
            radio.setAccessibleText("Mark choice " + number + " as the correct answer");
            correctRadios.add(radio);

            TextField field = new TextField();
            field.getStyleClass().add("ludo-text-field");
            field.setPromptText("Choice " + number);
            field.setAccessibleText("Answer choice " + number);
            HBox.setHgrow(field, Priority.ALWAYS);
            choiceFields.add(field);

            HBox row = new HBox(10, radio, field);
            row.setAlignment(Pos.CENTER_LEFT);
            choicesRows.getChildren().add(row);
        }
        VBox choicesSection = new VBox(6, choicesLabel, choicesHint, choicesRows);

        Label difficultyLabel = new Label("Difficulty");
        difficultyLabel.getStyleClass().add("ludo-section-label");
        FlowPane difficultyRow = new FlowPane(20, 8);
        difficultyRow.setAlignment(Pos.CENTER_LEFT);
        for (String name : DIFFICULTY_NAMES) {
            RadioButton radio = new RadioButton(name);
            radio.setToggleGroup(difficultyGroup);
            radio.setUserData(name);
            radio.getStyleClass().add("ludo-radio");
            difficultyRadios.add(radio);
            difficultyRow.getChildren().add(radio);
        }
        VBox difficultySection = new VBox(6, difficultyLabel, difficultyRow);

        Label errorTag = new Label("Error");
        errorTag.getStyleClass().add("ludo-tag");
        errorTag.setMinWidth(Region.USE_PREF_SIZE);
        errorText.getStyleClass().add("setup-message-text");
        errorText.setWrapText(true);
        errorText.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(errorText, Priority.ALWAYS);
        errorBox.getChildren().addAll(errorTag, errorText);
        errorBox.setAlignment(Pos.TOP_LEFT);
        errorBox.getStyleClass().add("setup-messages");
        errorBox.setAccessibleRole(AccessibleRole.TEXT);
        errorBox.setFocusTraversable(true);
        errorBox.setVisible(false);
        errorBox.setManaged(false);

        cancelButton.getStyleClass().addAll("ludo-button", "ludo-button-secondary", "admin-action-button");
        cancelButton.setMinWidth(Region.USE_PREF_SIZE);
        saveButton.getStyleClass().addAll("ludo-button", "ludo-button-primary", "admin-action-button");
        saveButton.setMinWidth(Region.USE_PREF_SIZE);
        saveButton.setOnAction(event -> submit());
        FlowPane buttons = new FlowPane(16, 10, cancelButton, saveButton);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(14, title, questionSection, choicesSection, difficultySection, errorBox, buttons);
        content.setAlignment(Pos.TOP_LEFT);
        content.getStyleClass().add("ludo-setup-page");
        content.setMaxWidth(CONTENT_MAX_WIDTH);
        content.setMaxHeight(Region.USE_PREF_SIZE);

        StackPane wrapper = new StackPane(content);
        wrapper.setAlignment(Pos.TOP_CENTER);
        root = new ScrollPane(wrapper);
        root.setFitToWidth(true);
        root.setFitToHeight(true);
        root.setFocusTraversable(false);
        root.getStyleClass().addAll("ludo-setup", "ludo-setup-scroll");
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /**
     * Sets what happens when Save is pressed. {@code null} means nothing happens.
     */
    public void setOnSave(OnSave action) {
        onSave = action;
    }

    /**
     * Sets what happens when Cancel is pressed. {@code null} means nothing happens.
     */
    public void setOnCancel(Runnable action) {
        cancelButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Prepares the form for adding a new question: empties all fields, clears selections and hides
     * any previous error message.
     */
    public void showAdd() {
        title.setText("Add Question");
        questionField.clear();
        for (TextField field : choiceFields) {
            field.clear();
        }
        correctGroup.selectToggle(null);
        difficultyGroup.selectToggle(null);
        clearError();
        root.setVvalue(0);
        Platform.runLater(questionField::requestFocus);
    }

    /**
     * Prepares the form for editing an existing question, filling every field with its current
     * values and hiding any previous error message.
     *
     * @param text         the question text
     * @param choices      the four answer choices
     * @param correctIndex zero-based index of the correct choice (0 to 3)
     * @param difficulty   "Easy", "Medium" or "Hard"
     */
    public void showEdit(String text, List<String> choices, int correctIndex, String difficulty) {
        title.setText("Edit Question");
        questionField.setText(text == null ? "" : text);
        for (int i = 0; i < CHOICE_COUNT; i++) {
            String value = choices != null && i < choices.size() && choices.get(i) != null ? choices.get(i) : "";
            choiceFields.get(i).setText(value);
        }
        if (correctIndex >= 0 && correctIndex < CHOICE_COUNT) {
            correctGroup.selectToggle(correctRadios.get(correctIndex));
        } else {
            correctGroup.selectToggle(null);
        }
        selectDifficulty(difficulty);
        clearError();
        root.setVvalue(0);
        Platform.runLater(questionField::requestFocus);
    }

    /**
     * Shows a validation or save error message while keeping everything the administrator typed.
     */
    public void showError(String message) {
        errorText.setText(message == null ? "" : message);
        errorText.setMinHeight(Region.USE_PREF_SIZE);
        errorBox.setMinHeight(Region.USE_PREF_SIZE);
        errorBox.setAccessibleText("Error: " + errorText.getText());
        errorBox.setVisible(true);
        errorBox.setManaged(true);
        errorBox.requestFocus();
        Platform.runLater(() -> root.setVvalue(1.0));
    }

    /**
     * Hides the error message without changing the form fields.
     */
    public void clearError() {
        errorText.setText("");
        errorBox.setAccessibleText(null);
        errorBox.setVisible(false);
        errorBox.setManaged(false);
    }

    private void selectDifficulty(String difficulty) {
        if (difficulty != null) {
            for (RadioButton radio : difficultyRadios) {
                if (difficulty.equalsIgnoreCase((String) radio.getUserData())) {
                    difficultyGroup.selectToggle(radio);
                    return;
                }
            }
        }
        difficultyGroup.selectToggle(null);
    }

    private void submit() {
        if (onSave == null) {
            return;
        }
        List<String> choices = new ArrayList<>(CHOICE_COUNT);
        for (TextField field : choiceFields) {
            choices.add(field.getText());
        }
        Toggle selectedCorrect = correctGroup.getSelectedToggle();
        int correctIndex = selectedCorrect == null ? -1 : (Integer) selectedCorrect.getUserData();
        Toggle selectedDifficulty = difficultyGroup.getSelectedToggle();
        String difficulty = selectedDifficulty == null ? null : (String) selectedDifficulty.getUserData();
        onSave.save(questionField.getText(), choices, correctIndex, difficulty);
    }
}
