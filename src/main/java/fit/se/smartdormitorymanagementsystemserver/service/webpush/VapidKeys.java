package fit.se.smartdormitorymanagementsystemserver.service.webpush;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Khóa đường cong P-256 dùng cho Web Push: đổi qua lại giữa dạng base64url thô (65 byte điểm công khai,
 * 32 byte khóa bí mật) mà trình duyệt / chuẩn VAPID dùng và đối tượng khóa của Java.
 */
public final class VapidKeys {
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final ECParameterSpec P256 = curve();

    private VapidKeys() {}

    /** Tham số đường cong secp256r1. */
    public static ECParameterSpec p256() {
        return P256;
    }

    /** Sinh cặp khóa P-256 mới. */
    public static KeyPair generate() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(P256);
        return generator.generateKeyPair();
    }

    /** Khóa công khai từ điểm không nén 65 byte (0x04 || X || Y). */
    public static ECPublicKey publicKey(byte[] uncompressed) throws GeneralSecurityException {
        if (uncompressed.length != 65 || uncompressed[0] != 0x04) {
            throw new GeneralSecurityException("Khóa công khai P-256 phải là điểm không nén 65 byte");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(uncompressed, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(uncompressed, 33, 65));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), P256));
    }

    /** Khóa bí mật từ số d 32 byte. */
    public static ECPrivateKey privateKey(byte[] d) throws GeneralSecurityException {
        return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), P256));
    }

    /** Điểm công khai dạng không nén 65 byte. */
    public static byte[] uncompressed(ECPublicKey key) {
        byte[] result = new byte[65];
        result[0] = 0x04;
        System.arraycopy(fixed(key.getW().getAffineX()), 0, result, 1, 32);
        System.arraycopy(fixed(key.getW().getAffineY()), 0, result, 33, 32);
        return result;
    }

    /** Số d 32 byte của khóa bí mật. */
    public static byte[] rawPrivate(ECPrivateKey key) {
        return fixed(key.getS());
    }

    public static byte[] decode(String base64Url) {
        return DECODER.decode(base64Url.trim());
    }

    public static String encode(byte[] bytes) {
        return ENCODER.encodeToString(bytes);
    }

    /** Số nguyên không dấu, đệm/cắt về đúng 32 byte. */
    private static byte[] fixed(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length == 32) return bytes;
        byte[] result = new byte[32];
        int copy = Math.min(bytes.length, 32);
        System.arraycopy(bytes, bytes.length - copy, result, 32 - copy, copy);
        return result;
    }

    private static ECParameterSpec curve() {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            return parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("JVM không hỗ trợ đường cong secp256r1", exception);
        }
    }
}
