package Model.question;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.List;

import Model.question.QuestionBankFormat.BankContents;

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
 * {@link QuestionBankFormat} parses the decrypted text.
 */
public class EncryptedQuestionBank implements QuestionBank {
    private boolean wasRestored = false;
    private BankContents contents;


    /**
     * Loads and validates the player's encrypted question bank. If the local file is missing,
     * creates its parent directories as needed and installs the bundled factory bank. If the
     * local file can be read but fails decryption or validation, replaces it with the factory bank.
     *
     * @param bankPath the path to the player's bank file, including a parent directory for first-time setup
     * @throws IOException           if a required directory cannot be created, a bank cannot be read,
     *                               or the factory bank cannot be written to the player's device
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
            List<String> lines = new String(decryptedPlayerBytes, StandardCharsets.UTF_8).lines().toList();
            contents = parseContents(lines);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            wasRestored = true;
            contents = extractAndLoadFactory(bankPath);
        }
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
     * Returns the admin password from the loaded bank.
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
     * or validation, or {@code false} if the local bank loaded successfully or the factory
     * bank was installed for the first time
     */
    public boolean wasRestored() {
        return wasRestored;
    }

    /**
     * Decrypts and validates the bundled factory bank before writing its encrypted bytes to the player's file.
     *
     * @param bankPath the destination for the encrypted factory bank
     * @return the admin password and questions from the factory bank
     * @throws IOException           if the factory resource cannot be read or the destination cannot be written
     * @throws IllegalStateException if the factory resource is missing or fails decryption or validation
     */
    private static BankContents extractAndLoadFactory(Path bankPath) throws IOException {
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
            List<String> lines = new String(decryptedBytes, StandardCharsets.UTF_8).lines().toList();
            var parsedContents = parseContents(lines);
            Files.write(bankPath, factoryBytes); // write the factory bytes to the player's file
            return parsedContents;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("cannot be decrypted or parsed", e);
        }
    }

    /**
     * Parses the decrypted bank with {@link QuestionBankFormat} and checks that the bank contains at
     * least one question for every {@link QuestionDifficulty}.
     *
     * @param text the decoded lines in file order
     * @return the admin password and questions in file order
     * @throws IllegalArgumentException if the decrypted text violates the bank format or any
     *                                  difficulty has no questions
     */
    private static BankContents parseContents(List<String> text) {
        var contents = QuestionBankFormat.readContents(text);
        var questions = contents.questions();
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

        return contents;
    }


}
