package Model.question;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Parses and formats the question bank's plaintext contents.
 * The first line contains the administrator password. Each subsequent line contains one question
 * with seven tab-separated fields.
 */
public final class QuestionBankFormat {
    private static final String DELIMITER = "\t";
    private static final String LINE_SEPARATOR = "\n";
    private static final int NUM_PARTS = 7;

    private QuestionBankFormat() {
    }

    /**
     * Reads the administrator password from the first line and parses each remaining line as a question.
     * A password line on its own yields an empty question list.
     *
     * @param lines the decoded lines in file order, with line terminators removed
     * @return the administrator password and the parsed questions
     * @throws IllegalArgumentException if there are no lines, the password is blank, or a question line
     *                                  is invalid
     * @throws NullPointerException     if the list or its first line is null
     */
    static BankContents readContents(List<String> lines) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("The question bank is empty");
        }
        if (lines.getFirst().isBlank()) {
            throw new IllegalArgumentException("The password line cannot be blank");
        }
        var password = lines.getFirst();
        var questions = lines.stream()
                .skip(1)
                .map(QuestionBankFormat::parseLine)
                .toList();
        return new BankContents(password, questions);
    }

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
     * @param line one question line without its line terminator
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

    /**
     * Formats the administrator password followed by one line per question, in list order.
     * A line feed ({@code \n}) follows the password and separates consecutive question lines.
     *
     * @param contents the bank contents, with a non-null, nonblank password free of line breaks
     * @return the plaintext bank contents
     * @throws NullPointerException if {@code contents} is null
     */
    public static String formatContents(BankContents contents) {
        String password = contents.password();
        String questions = contents.questions().stream()
                .map(QuestionBankFormat::formatLine)
                .collect(Collectors.joining(LINE_SEPARATOR));
        return password + LINE_SEPARATOR + questions;
    }

    /**
     * Formats a question as seven tab-separated fields in the order expected by {@link #parseLine(String)}.
     *
     * @param question the question to format
     * @return the formatted question line without a line terminator
     * @throws NullPointerException if {@code question} is null
     */
    static String formatLine(Question question) {
        return String.join(DELIMITER,
                question.text(),
                question.answers().get(0),
                question.answers().get(1),
                question.answers().get(2),
                question.answers().get(3),
                Integer.toString(question.correctIndex()),
                question.difficulty().name()
        );
    }

    /**
     * Holds the administrator password and questions represented in a bank file.
     *
     * @param password  the administrator password
     * @param questions the questions in file order, exposed as an unmodifiable list
     */
    public record BankContents(String password, List<Question> questions) {
        /**
         * Creates bank contents with an unmodifiable copy of the question list.
         *
         * @param password  the administrator password
         * @param questions the questions in file order
         * @throws NullPointerException if the question list or any of its elements is null
         */
        public BankContents {
            questions = List.copyOf(questions);
        }
    }

}
