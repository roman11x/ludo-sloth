package Model.question;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * Test data for PER-005: a bank of complete, distinct questions with realistic text lengths,
 * written as a real encrypted bank file. Never used with the player's real bank file.
 */
public final class LargeQuestionBank {
    public static final String PASSWORD = "Perf-Test-Password-1";

    private LargeQuestionBank() {
    }

    /**
     * @param count how many questions; split as evenly as possible over Easy, Medium and Hard
     * @return the questions, the difficulties taking turns
     */
    public static List<Question> questions(int count) {
        QuestionDifficulty[] levels = QuestionDifficulty.values();
        List<Question> questions = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            String text = "Question " + i + ": during a review of a desktop board game with a strict "
                    + "Model-View-Controller split, which statement about change number " + i
                    + " keeps the screens free of game rules while the behaviour stays the same?";
            List<String> answers = List.of(
                    "The Model notifies the Controller of change " + i + ", which updates the screens",
                    "Each screen reads the board directly for change " + i,
                    "The rules for change " + i + " are copied into every screen",
                    "The Controller is merged into the Model for change " + i);
            questions.add(new Question(text, answers, i % 4, levels[i % levels.length]));
        }
        return List.copyOf(questions);
    }

    /**
     * Writes {@code count} questions and {@link #PASSWORD} to {@code bankFile} in the encrypted
     * bank format, creating the parent folders.
     */
    public static void write(Path bankFile, int count) throws IOException {
        String plain = QuestionBankFormat.formatContents(
                new QuestionBankFormat.BankContents(PASSWORD, questions(count)));
        try {
            Files.createDirectories(bankFile.getParent());
            Files.write(bankFile, BankCrypto.encrypt(plain.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
