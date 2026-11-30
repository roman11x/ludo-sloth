package Model;

import java.util.List;

public class EncryptedQuestionBank {
    private static final String DELIMITER = "\t";
    private static final int NUM_PARTS = 7;

    /**
     * Parses a question-bank line containing exactly seven tab-separated fields into a {@link Question}.
     * <p>
     * In this example, each arrow represents a tab in the file.
     * <pre>{@code
     * Who owns the backlog? → Scrum Master → Product Owner → Developers → Customer → 1 → EASY
     * }</pre>
     *
     * <table>
     * <caption>Question line fields in file order</caption>
     * <tr><th scope="col">Field</th><th scope="col">What it contains</th><th scope="col">Becomes</th></tr>
     * <tr><td>1</td><td>The question text</td><td>{@link Question#text() text}</td></tr>
     * <tr><td>2–5</td><td>The four answer options</td><td>{@link Question#answers() answers}, in file order</td></tr>
     * <tr><td>6</td><td>The zero-based index of the correct answer ({@code 1} selects "Product Owner")</td>
     *     <td>{@link Question#correctIndex() correctIndex}, an {@code int} from 0 to 3</td></tr>
     * <tr><td>7</td><td>The difficulty name ({@code EASY}, {@code MEDIUM}, or {@code HARD})</td>
     *     <td>{@link Question#difficulty() difficulty}, a {@link QuestionDifficulty}</td></tr>
     * </table>
     *
     * @param line one line of question-bank data
     * @return the question with its answers, correct answer index, and difficulty
     * @throws IllegalArgumentException if the line is null or blank, has a field count other than seven,
     *                                  or contains invalid question data
     */
    static Question parseLine(String line) {
        if (line == null) {
            throw new IllegalArgumentException("Line cannot be null");
        }
        if (line.isBlank()) {
            throw new IllegalArgumentException("Line cannot be empty");
        }

        String[] parts = line.split(DELIMITER, -1);

        if (parts.length != NUM_PARTS) {
            throw new IllegalArgumentException("Got: " + parts.length +
                    ". But, line must contain exactly " + NUM_PARTS + " parts");
        }
        var questionText = parts[0];
        var answers = List.of(parts[1], parts[2], parts[3], parts[4]);
        var correctIndex = Integer.parseInt(parts[5]);
        var difficulty = QuestionDifficulty.valueOf(parts[6]);

        return new Question(questionText, answers, correctIndex, difficulty);
    }
}
