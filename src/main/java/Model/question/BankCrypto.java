package Model.question;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Encrypts and decrypts Ludo's question-bank data for storage using AES-GCM.
 * <p>
 * The stored bytes contain a 12-byte nonce, the ciphertext, and a 16-byte
 * authentication tag, in that order. Decryption verifies the tag before
 * returning the original bytes, so a changed or damaged file is rejected instead of being read
 * as wrong data (SEC-002).
 * <p>
 * The key is built into the application. This keeps the questions unreadable on disk, but it
 * does not stop someone who decompiles the JAR (an accepted limit, SRS 2.5).
 */
public final class BankCrypto {
    private static final String ENCRYPTION_ALGORITHM = "AES";
    private static final String KEY_BASE64 = "UVmLvXGroMToqgZBG7KPflwswERODhajzd3BdI+j0cA="; // Base64 encoded key
    private static final SecretKey KEY = new SecretKeySpec(Base64.getDecoder().decode(KEY_BASE64), ENCRYPTION_ALGORITHM);
    private static final String GCM_PARAMETERS = "AES/GCM/NoPadding";
    private static final int NONCE_LENGTH = 12; // In bytes.
    private static final int TAG_LENGTH_BITS = 128; // GCMParameterSpec takes the tag length in bits.
    private static final int TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8; // Tag length in bytes for the file length check.

    /**
     * Encrypts the question-bank bytes with a fresh random nonce.
     *
     * @param plainBytes the question bank data before encryption
     * @return the nonce followed by the ciphertext and its authentication tag
     * @throws GeneralSecurityException if the cipher cannot be initialized or encryption fails
     */
    public static byte[] encrypt(byte[] plainBytes) throws GeneralSecurityException {
        byte[] nonce = new byte[NONCE_LENGTH];
        new SecureRandom().nextBytes(nonce);
        GCMParameterSpec gcmSpec = new GCMParameterSpec(TAG_LENGTH_BITS, nonce);
        Cipher encryptor = Cipher.getInstance(GCM_PARAMETERS);
        encryptor.init(Cipher.ENCRYPT_MODE, KEY, gcmSpec);

        // In GCM mode, doFinal appends the authentication tag to the ciphertext.
        byte[] encryptedFile = encryptor.doFinal(plainBytes);
        byte[] joined = new byte[encryptedFile.length + nonce.length];
        System.arraycopy(nonce, 0, joined, 0, nonce.length);
        System.arraycopy(encryptedFile, 0, joined, nonce.length, encryptedFile.length);

        return joined;
    }

    /**
     * Verifies and decrypts question-bank bytes in the format produced by {@link #encrypt(byte[])}.
     *
     * @param fileBytes the stored nonce, ciphertext, and authentication tag
     * @return the original question-bank bytes
     * @throws AEADBadTagException if the input is too short to contain the nonce and tag,
     *                             or if authentication fails
     * @throws GeneralSecurityException if the cipher cannot be initialized or another decryption error occurs
     */
    public static byte[] decrypt(byte[] fileBytes) throws GeneralSecurityException {
        if (fileBytes.length < (NONCE_LENGTH + TAG_LENGTH_BYTES)) {
            throw new AEADBadTagException("File is too short to contain nonce and tag");
        }
        byte[] nonce = Arrays.copyOfRange(fileBytes, 0, NONCE_LENGTH);
        // Pass the ciphertext and its trailing tag together so GCM can verify the data.
        byte[] rest = Arrays.copyOfRange(fileBytes, NONCE_LENGTH, fileBytes.length);

        Cipher decryptor = Cipher.getInstance(GCM_PARAMETERS);
        GCMParameterSpec gcmSettings = new GCMParameterSpec(TAG_LENGTH_BITS, nonce);
        decryptor.init(Cipher.DECRYPT_MODE, KEY, gcmSettings);

        return decryptor.doFinal(rest);
    }
}
