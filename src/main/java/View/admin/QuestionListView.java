package View.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/**
 * Displays the question list of Question Administration: every question with its text,
 * difficulty and correct answer, and the total and per-difficulty counts.
 * <p>
 * Hooks for the next screens: Add, Edit, Delete and Change Password buttons go in the button row
 * next to "Back to Main Menu". Edit and Delete read the chosen row with
 * {@link #selectedQuestionIndex()}; after a change the controller calls
 * {@link #showQuestions} and {@link #showCounts} again, and the selected row is kept where possible.
 */
public class QuestionListView {

    private static final double CONTENT_MAX_WIDTH = 1100;
    private static final double MIN_TABLE_HEIGHT = 160;
    private static final double CELL_SIDE_PADDING = 16;
    private static final double HEADER_FONT_SIZE = 14;
    private static final double HEADER_PADDING = 20;
    private static final int DELETE_PREVIEW_MAX_LENGTH = 200;

    private final StackPane root;
    private final TableView<QuestionRow> table = new TableView<>();
    private final Label counts = new Label();
    private final HBox statusBox = new HBox(10);
    private final Button addButton;
    private final Button editButton;
    private final Button deleteButton;
    private final Button passwordButton;
    private final Button backButton;

    /** Builds the question list with an empty table. */
    public QuestionListView() {
        Label title = new Label("Question Bank");
        title.getStyleClass().add("ludo-screen-title");
        title.setMinHeight(Region.USE_PREF_SIZE);

        counts.getStyleClass().add("question-list-counts");
        counts.setWrapText(true);
        counts.setMinHeight(Region.USE_PREF_SIZE);

        // Rows grow to fit wrapped text; the table is virtualised, so only visible rows are built
        TableColumn<QuestionRow, String> number = column("No.", QuestionRow::number, 56, false);
        TableColumn<QuestionRow, String> question = column("Question", QuestionRow::text, 520, true);
        TableColumn<QuestionRow, String> difficulty = column("Difficulty", QuestionRow::difficulty, 100, false);
        TableColumn<QuestionRow, String> answer = column("Correct answer", QuestionRow::correctAnswer, 300, true);
        table.getColumns().setAll(List.of(number, question, difficulty, answer));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.getStyleClass().addAll("history-table", "question-table");
        table.setMinHeight(MIN_TABLE_HEIGHT);
        table.setPlaceholder(new Label("The question bank has no questions."));
        table.setAccessibleText("Questions in the bank");
        VBox.setVgrow(table, Priority.ALWAYS);

        statusBox.setAlignment(Pos.CENTER_LEFT);
        statusBox.setAccessibleRole(AccessibleRole.TEXT);
        statusBox.setVisible(false);
        statusBox.setManaged(false);

        addButton = actionButton("Add", true);
        editButton = actionButton("Edit", false);
        deleteButton = actionButton("Delete", false);
        passwordButton = actionButton("Change Password", false);
        backButton = actionButton("Back to Main Menu", false);

        // Edit and Delete are unavailable until a question is selected
        editButton.setDisable(true);
        deleteButton.setDisable(true);
        table.getSelectionModel().selectedIndexProperty().addListener((obs, oldIdx, newIdx) -> {
            boolean noneSelected = newIdx == null || newIdx.intValue() < 0;
            editButton.setDisable(noneSelected);
            deleteButton.setDisable(noneSelected);
        });

        FlowPane buttons = new FlowPane(10, 10, addButton, editButton, deleteButton, passwordButton, backButton);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(12, title, counts, table, statusBox, buttons);
        content.setAlignment(Pos.TOP_CENTER);
        content.setMaxWidth(CONTENT_MAX_WIDTH);
        root = new StackPane(content);
        root.getStyleClass().addAll("ludo-setup", "history-screen");
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /**
     * Sets what happens when Add is pressed. {@code null} means nothing happens.
     */
    public void setOnAdd(Runnable action) {
        addButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Sets what happens when Edit is pressed. {@code null} means nothing happens.
     */
    public void setOnEdit(Runnable action) {
        editButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Sets what happens when Delete is pressed. {@code null} means nothing happens.
     */
    public void setOnDelete(Runnable action) {
        deleteButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Sets what happens when Change Password is pressed. {@code null} means nothing happens.
     */
    public void setOnChangePassword(Runnable action) {
        passwordButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Sets what happens when "Back to Main Menu" is pressed. {@code null} means nothing happens.
     */
    public void setOnBack(Runnable action) {
        backButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Shows a confirmation or error banner above the action buttons.
     *
     * @param message the text to show
     * @param error   {@code true} for a rejection or save failure, {@code false} for a confirmation
     */
    public void showStatus(String message, boolean error) {
        Label tag = new Label(error ? "Error" : "Done");
        tag.getStyleClass().add(error ? "ludo-tag" : "results-tag-outline");
        tag.setMinWidth(Region.USE_PREF_SIZE);
        Label text = new Label(message == null ? "" : message);
        text.getStyleClass().add("results-status-text");
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        statusBox.setMinHeight(Region.USE_PREF_SIZE);
        statusBox.getChildren().setAll(tag, text);
        statusBox.getStyleClass().setAll("results-status",
                error ? "results-status-failed" : "results-status-saved");
        statusBox.setAccessibleText((error ? "Error: " : "Done: ") + text.getText());
        statusBox.setVisible(true);
        statusBox.setManaged(true);
    }

    /**
     * Hides any status or error banner.
     */
    public void clearStatus() {
        statusBox.getChildren().clear();
        statusBox.setAccessibleText(null);
        statusBox.setVisible(false);
        statusBox.setManaged(false);
    }

    /**
     * Asks the administrator to confirm deleting the selected question.
     *
     * @param questionText the text of the question to delete
     * @return {@code true} if the administrator confirmed deletion, {@code false} otherwise
     */
    public boolean confirmDelete(String questionText) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (root.getScene() != null && root.getScene().getWindow() != null) {
            alert.initOwner(root.getScene().getWindow());
        }
        alert.setTitle("Delete Question");
        alert.setHeaderText("Delete this question?");
        String preview = questionText == null ? "" : questionText.strip();
        if (preview.length() > DELETE_PREVIEW_MAX_LENGTH) {
            preview = preview.substring(0, DELETE_PREVIEW_MAX_LENGTH - 1) + "\u2026";
        }
        Label content = new Label(preview + "\n\nThis cannot be undone.");
        content.setWrapText(true);
        content.setMaxWidth(400);
        alert.getDialogPane().setContent(content);
        ButtonType deleteType = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(deleteType, cancelType);
        Button deleteBtn = (Button) alert.getDialogPane().lookupButton(deleteType);
        Button cancelBtn = (Button) alert.getDialogPane().lookupButton(cancelType);
        if (deleteBtn != null) {
            deleteBtn.setDefaultButton(false);
        }
        if (cancelBtn != null) {
            cancelBtn.setDefaultButton(true);
        }
        Optional<ButtonType> choice = alert.showAndWait();
        return choice.isPresent() && choice.get() == deleteType;
    }

    private static Button actionButton(String label, boolean primary) {
        Button button = new Button(label);
        button.getStyleClass().addAll("ludo-button",
                primary ? "ludo-button-primary" : "ludo-button-secondary",
                "admin-action-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setMinHeight(Region.USE_PREF_SIZE);
        return button;
    }

    /**
     * Replaces the table rows with the given questions, numbered from 1 in list order. The three
     * lists hold one entry per question, at the same positions.
     *
     * @param texts          the question texts
     * @param difficulties   each question's difficulty as shown, e.g. "Easy"
     * @param correctAnswers each question's correct answer as shown, e.g. "3. Model"
     * @throws IllegalArgumentException if the lists differ in size
     */
    public void showQuestions(List<String> texts, List<String> difficulties, List<String> correctAnswers) {
        if (texts.size() != difficulties.size() || texts.size() != correctAnswers.size()) {
            throw new IllegalArgumentException("One difficulty and one correct answer per question");
        }
        int selected = selectedQuestionIndex();
        List<QuestionRow> rows = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            rows.add(new QuestionRow(String.valueOf(i + 1), texts.get(i), difficulties.get(i), correctAnswers.get(i)));
        }
        table.getItems().setAll(rows);
        if (selected >= 0 && !rows.isEmpty()) {
            int keep = Math.min(selected, rows.size() - 1);
            table.getSelectionModel().select(keep);
            table.scrollTo(keep);
        }
    }

    /**
     * Shows how many questions the bank holds in total and at each difficulty.
     */
    public void showCounts(int total, int easy, int medium, int hard) {
        counts.setText(total + (total == 1 ? " question" : " questions") + " in total:   Easy " + easy
                + "   ·   Medium " + medium + "   ·   Hard " + hard);
    }

    /**
     * Hook for Edit and Delete: the position of the selected question in the list last shown.
     *
     * @return the zero-based index of the selected row, or -1 if no row is selected
     */
    public int selectedQuestionIndex() {
        return table.getSelectionModel().getSelectedIndex();
    }

    private static TableColumn<QuestionRow, String> column(String header, Function<QuestionRow, String> value,
                                                           double width, boolean wrap) {
        TableColumn<QuestionRow, String> column = new TableColumn<>(header);
        column.setCellValueFactory(cell -> new SimpleStringProperty(value.apply(cell.getValue())));
        column.setCellFactory(c -> new WrappingCell(column, wrap));
        Text headerText = new Text(header);
        headerText.setFont(Font.font(Font.getDefault().getFamily(), FontWeight.BOLD, HEADER_FONT_SIZE));
        double headerWidth = Math.ceil(headerText.getLayoutBounds().getWidth()) + HEADER_PADDING;
        column.setMinWidth(Math.max(Math.min(width, 90), headerWidth));
        column.setPrefWidth(Math.max(width, headerWidth));
        column.setSortable(false);
        column.setReorderable(false);
        return column;
    }

    /**
     * A cell whose text wraps within the column width, so long questions and answers stay readable.
     */
    private static final class WrappingCell extends TableCell<QuestionRow, String> {
        private final Text text = new Text();

        WrappingCell(TableColumn<QuestionRow, String> column, boolean wrap) {
            text.getStyleClass().add("question-table-text");
            if (wrap) {
                text.wrappingWidthProperty().bind(column.widthProperty().subtract(CELL_SIDE_PADDING));
            }
            setPrefHeight(Region.USE_COMPUTED_SIZE);
        }

        @Override
        protected void updateItem(String item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
            } else {
                text.setText(item);
                setGraphic(text);
            }
        }
    }

    /**
     * One question as shown in the table.
     */
    private record QuestionRow(String number, String text, String difficulty, String correctAnswer) {
    }
}
