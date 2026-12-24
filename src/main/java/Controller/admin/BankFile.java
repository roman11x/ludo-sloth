package Controller.admin;

import java.nio.file.Path;

/**
 * The one location of the player's encrypted question bank, next to the game history
 * ({@link Controller.history.HistoryFile}).
 */
public final class BankFile {
    private BankFile() {

    }

    /**
     * Resolves the bank path from the {@code user.home} system property.
     * {@link BankController} loads the bank from this path at startup; the file and folder are
     * created from the factory copy in the JAR when they are missing.
     *
     * @return the path to {@code Ludo Sloth/questions.enc} under the player's home directory
     */
    public static Path bankPath() {
        return Path.of(System.getProperty("user.home"), "Ludo Sloth", "questions.enc");
    }
}
