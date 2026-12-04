package Model.question;

import org.junit.jupiter.api.Test;

import javax.crypto.AEADBadTagException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BankCryptoTest {
    private final static String TEST_STRING = "this is a test string, it's unencrypted";
    private final static byte[] TEST_BYTES = TEST_STRING.getBytes(StandardCharsets.UTF_8);

    @Test
    void testEncryptionAndDecryption() throws GeneralSecurityException {
       var encryptedBytes = BankCrypto.encrypt(TEST_BYTES);
       var decryptedBytes = BankCrypto.decrypt(encryptedBytes);
       assertArrayEquals(TEST_BYTES, decryptedBytes);
    }

    @Test
    void changeInEncryptedFileIsDetected() throws GeneralSecurityException {
        var encryptedBytes = BankCrypto.encrypt(TEST_BYTES);
        encryptedBytes[12]++; // change the first byte after the nonce
        assertThrows(AEADBadTagException.class, () -> BankCrypto.decrypt(encryptedBytes));
    }

    @Test
    void shortFileIsDetected() throws GeneralSecurityException {
        var encryptedBytes = BankCrypto.encrypt(TEST_BYTES);
        var truncatedBytes = java.util.Arrays.copyOf(encryptedBytes, 5);
        assertThrows(AEADBadTagException.class, () -> BankCrypto.decrypt(truncatedBytes));
    }
}
