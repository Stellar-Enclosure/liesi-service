package top.egon.cola.tianshi.liesi.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Locale;

public final class InviteCodeGenerator {

    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private InviteCodeGenerator() {
    }

    public static String generateInviteCode(long tenantId, long customerId, String appCode, int attempt) {
        String normalizedApp = (appCode == null || appCode.isBlank())
                ? "smart-reader"
                : appCode.trim().toLowerCase(Locale.ROOT);
        String prefix = derivePrefix(normalizedApp);
        String seed = "liesi-invite:" + tenantId + ":" + normalizedApp + ":" + customerId + ":" + attempt;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(seed.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(8);
            sb.append(prefix);
            for (int i = 0; i < 6; i++) {
                int idx = (hash[i] & 0xFF) % ALPHABET.length();
                sb.append(ALPHABET.charAt(idx));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public static String generateSingleUseRedeemCode() {
        StringBuilder sb = new StringBuilder(12);
        sb.append("SR-");
        for (int i = 0; i < 4; i++) {
            sb.append(ALPHABET.charAt(SECURE_RANDOM.nextInt(ALPHABET.length())));
        }
        sb.append('-');
        for (int i = 0; i < 4; i++) {
            sb.append(ALPHABET.charAt(SECURE_RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String derivePrefix(String appCode) {
        if ("smart-reader".equals(appCode)) {
            return "SR";
        }
        String letters = appCode.replaceAll("[^a-zA-Z0-9]", "").toUpperCase(Locale.ROOT);
        if (letters.length() >= 2) {
            return letters.substring(0, 2);
        }
        return "LS";
    }
}
