package de.bebetter.backend.security;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** Einmalcodes nach RFC 6238 (HMAC-SHA1, 6 Stellen, 30 Sekunden), kompatibel mit gängigen Authenticator-Apps. */
@Component
public class TotpService {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int PERIOD = 30;
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public TotpService(Clock clock) {
        this.clock = clock;
    }

    /** Neues Geheimnis: 20 Zufallsbytes als Base32. */
    public String newSecret() {
        byte[] bytes = new byte[20];
        random.nextBytes(bytes);
        return base32(bytes);
    }

    public long currentStep() {
        return clock.instant().getEpochSecond() / PERIOD;
    }

    /**
     * Prüft die Eingabe gegen den vorigen, aktuellen und nächsten Schritt (Uhrabweichung).
     * Gibt den passenden Schritt zurück, der größer als {@code afterStep} sein muss, sonst -1.
     */
    public long verify(String secret, String input, long afterStep) {
        String digits = input == null ? "" : input.replaceAll("\\s", "");
        if (!digits.matches("\\d{6}")) return -1;
        long now = currentStep();
        long found = -1;
        for (long step = now - 1; step <= now + 1; step++) {
            // alle drei Schritte vergleichen (gleiche Laufzeit), den größten Treffer behalten
            boolean same = MessageDigest.isEqual(code(secret, step).getBytes(StandardCharsets.US_ASCII),
                    digits.getBytes(StandardCharsets.US_ASCII));
            if (same && step > afterStep) found = step;
        }
        return found;
    }

    /** Der Code für einen Schritt (auch für Tests). */
    public String code(String secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(decode(secret), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            return String.format("%06d", binary % 1_000_000);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public String uri(String account, String secret) {
        String issuer = "BeBetter Admin";
        return "otpauth://totp/" + enc(issuer) + ":" + enc(account) + "?secret=" + secret
                + "&issuer=" + enc(issuer) + "&algorithm=SHA1&digits=6&period=" + PERIOD;
    }

    /** QR-Code als SVG (weißer Grund mit Ruhezone, damit er in jedem Design lesbar bleibt). */
    public String qrSvg(String text) {
        try {
            var matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.MARGIN, 0, EncodeHintType.CHARACTER_SET, "UTF-8"));
            int size = matrix.getWidth();
            int quiet = 4;
            StringBuilder path = new StringBuilder();
            for (int y = 0; y < matrix.getHeight(); y++)
                for (int x = 0; x < size; x++)
                    if (matrix.get(x, y)) path.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
            int total = size + 2 * quiet;
            return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"" + -quiet + " " + -quiet + " " + total + " "
                    + total + "\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"QR code\">"
                    + "<rect x=\"" + -quiet + "\" y=\"" + -quiet + "\" width=\"" + total + "\" height=\"" + total
                    + "\" style=\"fill:#fff;stroke:none\"/><path d=\"" + path + "\" style=\"fill:#000;stroke:none\"/></svg>";
        } catch (WriterException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    static String base32(byte[] data) {
        StringBuilder out = new StringBuilder();
        int buffer = 0, bits = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                out.append(ALPHABET.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) out.append(ALPHABET.charAt((buffer << (5 - bits)) & 31));
        return out.toString();
    }

    static byte[] decode(String text) {
        String clean = text.replace(" ", "").replace("=", "").toUpperCase();
        ByteBuffer out = ByteBuffer.allocate(clean.length() * 5 / 8);
        int buffer = 0, bits = 0;
        for (char c : clean.toCharArray()) {
            int value = ALPHABET.indexOf(c);
            if (value < 0) throw new IllegalArgumentException("Not Base32");
            buffer = (buffer << 5) | value;
            bits += 5;
            if (bits >= 8) {
                out.put((byte) ((buffer >> (bits - 8)) & 0xff));
                bits -= 8;
            }
        }
        return java.util.Arrays.copyOf(out.array(), out.position());
    }
}
