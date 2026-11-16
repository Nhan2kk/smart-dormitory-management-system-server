package fit.se.smartdormitorymanagementsystemserver.service.webpush;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Kiểm tra mã hóa Web Push theo ví dụ của RFC 8291 (Section 5 / Appendix A) và chữ ký VAPID. */
class WebPushCryptoTest {
    private static byte[] b64(String value) {
        return VapidKeys.decode(value.replace(" ", ""));
    }

    @Test
    void encryptsRfc8291Example() throws Exception {
        byte[] plaintext = b64("V2hlbiBJIGdyb3cgdXAsIEkgd2FudCB0byBiZSBhIHdhdGVybWVsb24");
        byte[] asPublic = b64("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        byte[] asPrivate = b64("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        byte[] uaPublic = b64("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] salt = b64("DGv6ra1nlYgDCS1FRnbzlw");
        byte[] auth = b64("BTBZMqHH6r4Tts7J_aSIgg");

        KeyPair serverKeys = new KeyPair(VapidKeys.publicKey(asPublic), VapidKeys.privateKey(asPrivate));
        byte[] result = new WebPushEncryptor().encrypt(
                plaintext, VapidKeys.publicKey(uaPublic), uaPublic, auth, serverKeys, asPublic, salt);

        byte[] header = b64("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
                + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        byte[] ciphertext = b64("8pfeW0KbunFT06SuDKoJH9Ql87S1QUrdirN6GcG7sFz1y1sqLgVi1VhjVkHsUoEsbI_0LpXMuGvnzQ");
        byte[] expected = new byte[header.length + ciphertext.length];
        System.arraycopy(header, 0, expected, 0, header.length);
        System.arraycopy(ciphertext, 0, expected, header.length, ciphertext.length);
        assertEquals(86, header.length);
        assertArrayEquals(expected, result);
    }

    @Test
    void roundTripsKeyEncoding() throws Exception {
        KeyPair pair = VapidKeys.generate();
        byte[] publicBytes = VapidKeys.uncompressed((ECPublicKey) pair.getPublic());
        byte[] privateBytes = VapidKeys.rawPrivate((ECPrivateKey) pair.getPrivate());
        assertEquals(65, publicBytes.length);
        assertEquals(32, privateBytes.length);
        assertArrayEquals(publicBytes, VapidKeys.uncompressed(VapidKeys.publicKey(publicBytes)));
        assertEquals(((ECPrivateKey) pair.getPrivate()).getS(), VapidKeys.privateKey(privateBytes).getS());
    }

    @Test
    void signsVapidTokenVerifiableWithPublicKey() throws Exception {
        KeyPair pair = VapidKeys.generate();
        String publicKey = VapidKeys.encode(VapidKeys.uncompressed((ECPublicKey) pair.getPublic()));
        Clock clock = Clock.fixed(Instant.parse("2026-11-16T00:00:00Z"), ZoneOffset.UTC);
        VapidTokenSigner signer = new VapidTokenSigner((ECPrivateKey) pair.getPrivate(), publicKey,
                "https://sdms.example", clock);

        String header = signer.authorization(URI.create("https://fcm.googleapis.com/fcm/send/abc"));
        assertTrue(header.startsWith("vapid t="));
        assertTrue(header.endsWith(", k=" + publicKey));

        String jwt = header.substring("vapid t=".length(), header.indexOf(", k="));
        String[] parts = jwt.split("\\.");
        assertEquals(3, parts.length);
        String claims = new String(VapidKeys.decode(parts[1]), StandardCharsets.UTF_8);
        assertTrue(claims.contains("\"aud\":\"https://fcm.googleapis.com\""));
        assertTrue(claims.contains("\"sub\":\"https://sdms.example\""));

        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(pair.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(verifier.verify(VapidKeys.decode(parts[2])));
    }

    @Test
    void acceptsOnlyKnownPushServices() {
        assertDoesNotThrow(() -> WebPushService.requirePushServiceEndpoint("https://web.push.apple.com/QH1x"));
        assertDoesNotThrow(() -> WebPushService.requirePushServiceEndpoint("https://fcm.googleapis.com/fcm/send/x"));
        assertDoesNotThrow(() -> WebPushService.requirePushServiceEndpoint(
                "https://updates.push.services.mozilla.com/wpush/v2/x"));
        assertThrows(ApiException.class, () -> WebPushService.requirePushServiceEndpoint("http://fcm.googleapis.com/x"));
        assertThrows(ApiException.class, () -> WebPushService.requirePushServiceEndpoint("https://169.254.169.254/latest"));
        assertThrows(ApiException.class, () -> WebPushService.requirePushServiceEndpoint("https://evilpush.apple.com.attacker.io/x"));
    }
}
