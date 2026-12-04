package Model.question;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.List;

/**
 * Supplies Ludo's questions and admin password from an encrypted file on the player's device.
 * The game ships with a factory bank at {@code /questions.enc}, which is copied to the player's
 * device when the local bank is missing or when its contents fail decryption or validation.
 * <p>
 * The file is never readable on disk (SEC-002): it is decrypted only into memory, once, in the
 * constructor. Restoring the factory bank follows SEC-003; {@link #wasRestored()} tells the caller
 * whether the player must be told about it. The factory bank holds 10 questions per difficulty
 * (DATA-004), and a bank missing any difficulty is treated as broken
 * (part of DATA-003).
 * <p>
 * Decrypted text format: line 1 is the administrator password, then one question per line with
 * seven tab-separated fields: text, answers 1 to 4, the zero-based correct index, and the
 * difficulty name (for example {@code EASY}).
 */
public class EncryptedQuestionBank implements QuestionBank {
    private static final String DELIMITER = "\t";
    private static final int NUM_PARTS = 7;
    private Contents contents;
    private  boolean wasRestored = false;



    /**
     * Loads and validates the player's encrypted question bank. If the local file is missing,
     * creates its parent directories as needed and installs the bundled factory bank. If the
     * local file can be read but fails decryption or validation, replaces it with the factory bank.
     *
     * @param bankPath the path to the player's bank file, including a parent directory for first-time setup
     * @throws IOException if a required directory cannot be created, a bank cannot be read,
     *                     or the factory bank cannot be written to the player's device
     * @throws IllegalStateException if the bundled factory bank is needed and is missing or invalid
     */

    public EncryptedQuestionBank(Path bankPath) throws IOException {
        if (Files.notExists(bankPath)) {
            Files.createDirectories(bankPath.getParent()); // create the directory if it doesn't exist
            contents = extractAndLoadFactory(bankPath);
            return; // do not proceed if the file does not exist
        }

        byte[] encryptedPlayerBytes = Files.readAllBytes(bankPath);
        byte[] decryptedPlayerBytes;
        try {
            decryptedPlayerBytes = BankCrypto.decrypt(encryptedPlayerBytes);
            List<String> lines =  new String(decryptedPlayerBytes, StandardCharsets.UTF_8).lines().toList();
            contents = parseContents(lines);
        } catch (GeneralSecurityException  | IllegalArgumentException e) {
            wasRestored = true;
            contents = extractAndLoadFactory(bankPath);
        }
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

    /**
     * Returns the questions in the loaded bank in file order.
     *
     * @return a non-null, unmodifiable list of questions
     */
    @Override
    public List<Question> allQuestions() {
        return contents.questions();
    }

    /**
     * Returns the admin password stored on the first line of the loaded bank.
     *
     * @return the non-blank admin password
     */
    public String adminPassword() {
        return contents.password();
    }

    /**
     * Reports whether loading an existing local bank triggered a factory restore.
     *
     * @return {@code true} if the factory bank replaced an existing bank that failed decryption
     *         or validation, or {@code false} if the local bank loaded successfully or the factory
     *         bank was installed for the first time
     */
    public boolean wasRestored() {
        return wasRestored;
    }

    /**
     * Decrypts and validates the bundled factory bank before writing its encrypted bytes to the player's file.
     *
     * @param bankPath the destination for the encrypted factory bank
     * @return the admin password and questions from the factory bank
     * @throws IOException if the factory resource cannot be read or the destination cannot be written
     * @throws IllegalStateException if the factory resource is missing or fails decryption or validation
     */
    private static Contents extractAndLoadFactory(Path bankPath) throws IOException {
        byte[] factoryBytes;
        try (InputStream in = EncryptedQuestionBank.class.getResourceAsStream("/questions.enc")) {
            if (in == null) {
                throw new IllegalStateException("Factory question bank file not found in the jar");
            }
            factoryBytes = in.readAllBytes();
        }
        byte[] decryptedBytes;
        try {
            decryptedBytes = BankCrypto.decrypt(factoryBytes);
            List<String> lines =  new String(decryptedBytes, StandardCharsets.UTF_8).lines().toList();
            var parsedContents =  parseContents(lines);
            Files.write(bankPath, factoryBytes); // write the factory bytes to the player's file
            return parsedContents;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("cannot be decrypted or parsed", e);
        }
    }

    /**
     * Parses the decrypted bank, using the first line as the admin password and each remaining line
     * as a question. The bank must contain at least one question for every {@link QuestionDifficulty}.
     *
     * @param text the decoded lines in file order
     * @return the admin password and questions in file order
     * @throws IllegalArgumentException if the bank is empty, the password is blank, a question row
     *                                  is invalid, or any difficulty has no questions
     */
    private static Contents parseContents(List<String> text) {
        if (text.isEmpty()) {
            throw new IllegalArgumentException("The question bank is empty");
        }
        if (text.getFirst().isBlank()) {
            throw new IllegalArgumentException("The password line cannot be blank");
        }
        var password = text.getFirst();
        var questions = text.stream()
                .skip(1)
                .map(EncryptedQuestionBank::parseLine)
                .toList();
        if (questions.isEmpty()) {
            throw new IllegalArgumentException("No questions found");
        }

        for (QuestionDifficulty difficulty : QuestionDifficulty.values()) {
            boolean found = questions.stream()
                    .anyMatch(question -> question.difficulty() == difficulty); // true if there's a question with this difficulty
            if (!found) {
                throw new IllegalArgumentException("No questions found for difficulty: " + difficulty);
            }
        }

        return new Contents(password, questions);
    }




    private record Contents(String password, List<Question> questions) {}
}
