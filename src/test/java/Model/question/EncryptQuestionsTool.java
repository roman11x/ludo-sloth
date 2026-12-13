package Model.question;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Regenerates the game's encrypted factory question bank at {@code src/main/resources/questions.enc}.
 * Run {@link #main(String[])} manually from the project root after editing {@code src/test/resources/questions.txt}.
 * The tool validates the password line and question rows before overwriting the encrypted bank.
 */
public class EncryptQuestionsTool {
    public static void main(String[] args) throws Exception {
        Path source = Path.of("src/test/resources/questions.txt"); // Unencrypted questions & admin passwords source file
        Path destination = Path.of("src/main/resources/questions.enc"); // Encrypted questions & admin passwords destination file
        String text = Files.readString(source); // Read the contents of the source file

        var contents = QuestionBankFormat.readContents(text.lines().toList());

        byte[] textBytes = text.getBytes(StandardCharsets.UTF_8);
        byte[] encryptedBytes = BankCrypto.encrypt(textBytes);

        Files.write(destination, encryptedBytes);
        System.out.println("Wrote: " + contents.questions().size() + " lines to " + destination);
    }
}
