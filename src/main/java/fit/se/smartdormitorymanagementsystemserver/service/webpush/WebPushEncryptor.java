package fit.se.smartdormitorymanagementsystemserver.service.webpush;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mã hóa nội dung thông báo theo RFC 8291 (Message Encryption for Web Push) với mã hóa nội dung
 * {@code aes128gcm} (RFC 8188), chỉ dùng thư viện chuẩn của Java. Kết quả là phần thân request gửi tới
 * dịch vụ đẩy, kèm header {@code Content-Encoding: aes128gcm}.
 */
public class WebPushEncryptor {
    /** Kích thước bản ghi; nội dung thông báo luôn nằm gọn trong một bản ghi. */
    private static final int RECORD_SIZE = 4096;
    /** Tối đa phần nội dung để một bản ghi đủ chứa (trừ 16 byte tag và 1 byte phân cách). */
    public static final int MAX_PLAINTEXT = RECORD_SIZE - 17 - 86;

    private final SecureRandom random;

    public WebPushEncryptor() {
        this(new SecureRandom());
    }

    WebPushEncryptor(SecureRandom random) {
        this.random = random;
    }

    /**
     * Mã hóa {@code plaintext} cho trình duyệt có khóa công khai {@code p256dh} (65 byte) và bí mật
     * {@code authSecret} (16 byte).
     */
    public byte[] encrypt(byte[] plaintext, byte[] p256dh, byte[] authSecret) throws GeneralSecurityException {
        if (plaintext.length > MAX_PLAINTEXT) {
            throw new GeneralSecurityException("Nội dung thông báo đẩy quá dài");
        }
        ECPublicKey userAgentKey = VapidKeys.publicKey(p256dh);
        KeyPair ephemeral = VapidKeys.generate();
        byte[] serverPublic = VapidKeys.uncompressed((ECPublicKey) ephemeral.getPublic());
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return encrypt(plaintext, userAgentKey, p256dh, authSecret, ephemeral, serverPublic, salt);
    }

    /** Phần lõi tách riêng để kiểm thử với khóa và salt cố định. */
    byte[] encrypt(byte[] plaintext, ECPublicKey userAgentKey, byte[] userAgentPublic, byte[] authSecret,
            KeyPair ephemeral, byte[] serverPublic, byte[] salt) throws GeneralSecurityException {
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(ephemeral.getPrivate());
        agreement.doPhase(userAgentKey, true);
        byte[] sharedSecret = agreement.generateSecret();

        // IKM = HKDF(auth_secret, ecdh_secret, "WebPush: info" || 0x00 || ua_public || as_public, 32)
        byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), userAgentPublic, serverPublic);
        byte[] ikm = expand(extract(authSecret, sharedSecret), keyInfo, 32);

        byte[] prk = extract(salt, ikm);
        byte[] contentKey = expand(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = expand(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

        // Một bản ghi duy nhất: nội dung || 0x02 (dấu bản ghi cuối), không đệm.
        byte[] record = Arrays.copyOf(plaintext, plaintext.length + 1);
        record[plaintext.length] = 0x02;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(contentKey, "AES"), new GCMParameterSpec(128, nonce));
        byte[] ciphertext = cipher.doFinal(record);

        // Header aes128gcm: salt(16) || rs(4) || idlen(1) || keyid(65 = khóa công khai tạm của máy chủ).
        ByteBuffer header = ByteBuffer.allocate(16 + 4 + 1 + serverPublic.length);
        header.put(salt).putInt(RECORD_SIZE).put((byte) serverPublic.length).put(serverPublic);
        return concat(header.array(), ciphertext);
    }

    /** HKDF-Extract (HMAC-SHA-256). */
    static byte[] extract(byte[] salt, byte[] inputKeyMaterial) throws GeneralSecurityException {
        return hmac(salt, inputKeyMaterial);
    }

    /** HKDF-Expand cho độ dài ≤ 32 byte (một khối). */
    static byte[] expand(byte[] prk, byte[] info, int length) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(prk, concat(info, new byte[] {1})), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] part : parts) output.writeBytes(part);
        return output.toByteArray();
    }
}
