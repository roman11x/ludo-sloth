package View;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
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

    private final StackPane root;
    private final TableView<QuestionRow> table = new TableView<>();
    private final Label counts = new Label();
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

        backButton = new Button("Back to Main Menu");
        backButton.getStyleClass().addAll("ludo-button", "ludo-button-secondary");
        backButton.setMinHeight(Region.USE_PREF_SIZE);
        HBox buttons = new HBox(16, backButton);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(12, title, counts, table, buttons);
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
     * Sets what happens when "Back to Main Menu" is pressed. {@code null} means nothing happens.
     */
    public void setOnBack(Runnable action) {
        backButton.setOnAction(action == null ? null : event -> action.run());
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
        column.setMinWidth(Math.min(width, 90));
        column.setPrefWidth(width);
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
