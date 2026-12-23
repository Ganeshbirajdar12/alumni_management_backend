package com.example.AlumniManagementSytem.ServiceImpl;

import com.example.AlumniManagementSytem.Service.CaptchaService;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CaptchaServiceImpl implements CaptchaService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private static final int TTL_SECONDS = 300; // 5 minutes
    private static final int MAX_STORE_SIZE = 10000;

    private static final String[] CHAR_COLORS = {
            "#312e81", "#4f46e5", "#6d28d9", "#0e7490", "#1e293b", "#4338ca"
    };
    private static final String[] NOISE_COLORS = {
            "#a5b4fc", "#67e8f9", "#c4b5fd", "#94a3b8", "#818cf8"
    };

    private final SecureRandom random = new SecureRandom();
    private final Map<String, CaptchaEntry> store = new ConcurrentHashMap<>();

    private record CaptchaEntry(String expectedCode, Instant expiresAt) {}

    @Override
    public CaptchaChallenge generateChallenge() {
        purgeExpired();

        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }

        String captchaId = UUID.randomUUID().toString();
        store.put(captchaId, new CaptchaEntry(code.toString(), Instant.now().plusSeconds(TTL_SECONDS)));

        String svg = buildSvg(code.toString());
        String dataUrl = "data:image/svg+xml;base64," +
                Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));

        return new CaptchaChallenge(captchaId, dataUrl, TTL_SECONDS);
    }

    @Override
    public boolean validateAndConsume(String captchaId, String answer) {
        if (captchaId == null || captchaId.isBlank() || answer == null || answer.isBlank()) {
            return false;
        }
        // Single-use atomic removal prevents replay and brute-force against a single challenge
        CaptchaEntry entry = store.remove(captchaId.trim());
        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            return false;
        }
        return entry.expectedCode().equals(answer.trim().toUpperCase(Locale.ROOT));
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        store.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
        if (store.size() > MAX_STORE_SIZE) {
            store.clear();
        }
    }

    private String buildSvg(String code) {
        StringBuilder sb = new StringBuilder();
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"184\" height=\"52\" viewBox=\"0 0 184 52\">");
        sb.append("<defs><linearGradient id=\"bg\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\">")
                .append("<stop offset=\"0%\" stop-color=\"#eef2ff\"/>")
                .append("<stop offset=\"100%\" stop-color=\"#ecfeff\"/>")
                .append("</linearGradient></defs>");
        sb.append("<rect width=\"184\" height=\"52\" rx=\"10\" fill=\"url(#bg)\"/>");

        // Subtle curved interference lines
        for (int i = 0; i < 5; i++) {
            int y1 = 8 + random.nextInt(36);
            int y2 = 8 + random.nextInt(36);
            int cy = random.nextInt(52);
            String color = NOISE_COLORS[random.nextInt(NOISE_COLORS.length)];
            sb.append("<path d=\"M 4 ").append(y1)
                    .append(" Q 92 ").append(cy)
                    .append(" 180 ").append(y2)
                    .append("\" stroke=\"").append(color)
                    .append("\" stroke-width=\"1.5\" fill=\"none\" opacity=\"0.65\"/>");
        }

        // Subtle scatter dots
        for (int i = 0; i < 24; i++) {
            int cx = 6 + random.nextInt(172);
            int cy = 6 + random.nextInt(40);
            double r = 1.0 + random.nextDouble() * 1.1;
            String color = NOISE_COLORS[random.nextInt(NOISE_COLORS.length)];
            sb.append("<circle cx=\"").append(cx)
                    .append("\" cy=\"").append(cy)
                    .append("\" r=\"").append(String.format(Locale.ROOT, "%.1f", r))
                    .append("\" fill=\"").append(color)
                    .append("\" opacity=\"0.55\"/>");
        }

        // Distorted characters
        for (int i = 0; i < code.length(); i++) {
            char ch = code.charAt(i);
            int x = 18 + i * 26 + random.nextInt(5) - 2;
            int y = 32 + random.nextInt(8) - 3;
            int angle = random.nextInt(38) - 19;
            int fontSize = 23 + random.nextInt(4);
            String color = CHAR_COLORS[random.nextInt(CHAR_COLORS.length)];
            sb.append("<text x=\"").append(x)
                    .append("\" y=\"").append(y)
                    .append("\" fill=\"").append(color)
                    .append("\" font-family=\"monospace,sans-serif\" font-size=\"").append(fontSize)
                    .append("\" font-weight=\"800\" transform=\"rotate(").append(angle)
                    .append(" ").append(x).append(" ").append(y)
                    .append(")\">").append(ch).append("</text>");
        }

        sb.append("</svg>");
        return sb.toString();
    }
}
