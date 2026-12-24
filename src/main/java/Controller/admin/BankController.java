package Controller.admin;

import Model.question.EncryptedQuestionBank;
import Model.question.QuestionBank;
import Model.question.admin.PersistentBankAdmin;
import Model.question.admin.QuestionBankAdmin;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Loads the protected question bank once at application startup (US-12, SEC-002, SEC-003) and
 * reports the outcome, so the View can show the matching message without touching the Model.
 * <p>
 * A file that is missing or damaged is handled by {@link EncryptedQuestionBank} itself (restored
 * from the factory copy). Only a disk failure, such as a path that cannot be read or created,
 * makes loading fail; the game cannot run without its questions, so the application then closes.
 * <p>
 * Gameplay and administration share the loaded {@link EncryptedQuestionBank}.
 * {@link PersistentBankAdmin} saves question and administrator password changes to the
 * player's encrypted bank file (ADM-006, ADM-008).
 */
public class BankController {
    private EncryptedQuestionBank bank;
    private boolean loadingFailed = false;
    private QuestionBankAdmin adminBank;

    /**
     * Loads the question bank from {@code bankPath} and passes it to {@link PersistentBankAdmin}.
     * Records disk failures for {@link #loadingFailed()}.
     *
     * @param bankPath the path to the player's bank file, normally returned by {@link BankFile#bankPath()}
     */
    public BankController(Path bankPath) {
        try {
            this.bank = new EncryptedQuestionBank(bankPath);
            this.adminBank = new PersistentBankAdmin(bank);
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
     * Returns the question bank loaded at startup to other controllers for gameplay.
     *
     * @return the loaded question bank, or {@code null} if {@link #loadingFailed()} is {@code true}
     */
    public QuestionBank getBank() {
        return bank;
    }

    /**
     * Provides administrative access to the same bank that {@link #getBank()} exposes for gameplay.
     *
     * @return the persistent admin bank, or {@code null} if {@link #loadingFailed()} is {@code true}
     */
    QuestionBankAdmin getAdminBank() {
        return adminBank;
    }
}
