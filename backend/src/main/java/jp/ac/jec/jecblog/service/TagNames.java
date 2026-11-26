package jp.ac.jec.jecblog.service;

import java.text.Normalizer;
import java.util.Locale;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class TagNames {
    private TagNames() {}
    public static String display(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).replaceAll("(?U)\\s+", " ").strip();
    }
    public static String key(String value) { return display(value).toLowerCase(Locale.ROOT); }
    public static String slug(String value) {
        String key = key(value);
        String prefix = key.replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (prefix.isEmpty()) prefix = "tag";
        prefix = prefix.substring(0, Math.min(30, prefix.length())).replaceAll("-$", "");
        try {
            return prefix + "-" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }
}
