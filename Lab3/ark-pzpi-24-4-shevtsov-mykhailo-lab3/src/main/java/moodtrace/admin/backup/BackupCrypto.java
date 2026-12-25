package moodtrace.admin.backup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Формат файла копії: "MTB1" | IV (12 байт) | AES-256-GCM(gzip(JSON)).
 * Адміністратор може завантажити файл, але без ключа сервера не прочитає нотатки.
 */
public final class BackupCrypto {
    private static final byte[] MAGIC = "MTB1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV = 12;

    private BackupCrypto() {}

    public static byte[] encrypt(byte[] plain, String secret) {
        try {
            ByteArrayOutputStream zipped = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(zipped)) {
                gz.write(plain);
            }
            byte[] iv = new byte[IV];
            new SecureRandom().nextBytes(iv);
            byte[] body = cipher(Cipher.ENCRYPT_MODE, secret, iv).doFinal(zipped.toByteArray());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(MAGIC);
            out.write(iv);
            out.write(body);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    /** IllegalArgumentException — не той формат, чужий ключ або файл змінено. */
    public static byte[] decrypt(byte[] data, String secret) {
        if (data.length < MAGIC.length + IV + 16
                || !Arrays.equals(Arrays.copyOf(data, MAGIC.length), MAGIC)) {
            throw new IllegalArgumentException("Not a MoodTrace backup file");
        }
        try {
            byte[] iv = Arrays.copyOfRange(data, MAGIC.length, MAGIC.length + IV);
            byte[] zipped = cipher(Cipher.DECRYPT_MODE, secret, iv)
                    .doFinal(data, MAGIC.length + IV, data.length - MAGIC.length - IV);
            try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(zipped))) {
                return gz.readAllBytes();
            }
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalArgumentException("Backup is damaged or encrypted with another key", e);
        }
    }

    private static Cipher cipher(int mode, String secret, byte[] iv) throws GeneralSecurityException {
        byte[] key = MessageDigest.getInstance("SHA-256")
                .digest(secret.getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(MAGIC);
        return cipher;
    }
}
