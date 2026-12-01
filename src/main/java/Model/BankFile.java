package Model;

import java.nio.file.Path;

/**
 * Defines the default location of the player's encrypted question bank in the Ludo Sloth data directory.
 */
public final class BankFile {
    private BankFile() {

    }

    /**
     * Resolves the bank path from the {@code user.home} system property.
     * Pass this path to {@link EncryptedQuestionBank#EncryptedQuestionBank(Path)} to load the
     * local bank or install the bundled factory bank when the local file is missing.
     *
     * @return the path to {@code Ludo Sloth/questions.enc} under the player's home directory
     */
    public static Path bankPath() {
        return Path.of(System.getProperty("user.home"), "Ludo Sloth", "questions.enc");
    }
}
