package Controller;

import Model.question.EncryptedQuestionBank;
import Model.question.QuestionBank;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Loads the protected question bank once at application startup (US-12, SEC-002, SEC-003) and
 * reports the outcome, so the View can show the matching message without touching the Model.
 * <p>
 * A file that is missing or damaged is handled by {@link EncryptedQuestionBank} itself (restored
 * from the factory copy). Only a disk failure, such as a path that cannot be read or created,
 * makes loading fail; the game cannot run without its questions, so the application then closes.
 */
public class BankController {
    private EncryptedQuestionBank bank;
    private boolean loadingFailed = false;

    /**
     * Loads the bank from {@code bankPath}; never throws for a disk failure, which is recorded instead.
     *
     * @param bankPath the player's bank file, normally {@link BankFile#bankPath()}; tests pass a temporary folder
     */
    public BankController(Path bankPath) {
        try {
            this.bank = new EncryptedQuestionBank(bankPath);
        } catch (IOException e) {
            loadingFailed = true;
        }
    }

    /**
     * Tells whether the bank could not be loaded because of a disk failure.
     *
     * @return {@code true} if reading or creating the bank file failed; {@code false} if the bank is loaded
     */
    public boolean loadingFailed() {
        return loadingFailed;
    }

    /**
     * Tells whether the player's bank file was damaged and replaced with the factory copy (SEC-003).
     *
     * @return {@code true} if the factory copy was restored; {@code false} otherwise, including when
     *         loading failed
     */
    public boolean wasRestored() {
        if (loadingFailed) {
            return false;
        }
        return bank.wasRestored();
    }

    /**
     * Returns the loaded bank to other controllers; package-private so the View cannot reach the Model.
     *
     * @return the loaded question bank, or {@code null} if {@link #loadingFailed()} is {@code true}
     */
    QuestionBank getBank() {
        return bank;
    }
}
