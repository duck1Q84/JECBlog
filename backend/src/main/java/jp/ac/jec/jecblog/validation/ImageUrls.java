package jp.ac.jec.jecblog.validation;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

/** Shared rule for avatar and cover image URLs. */
public final class ImageUrls {
    public static final String UPLOAD_PREFIX = "/api/images/";
    public static final Pattern TOKEN = Pattern.compile("[0-9a-f]{32}");

    private ImageUrls() {}

    /** An absolute HTTP(S) URL without credentials, or the path of an image uploaded to this server. */
    public static boolean isAllowed(String value) {
        if (value == null) return true;
        if (value.startsWith(UPLOAD_PREFIX)) return TOKEN.matcher(value.substring(UPLOAD_PREFIX.length())).matches();
        if (value.contains("\\")) return false;
        try {
            URI uri = new URI(value);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    public static String uploadedPath(String token) {
        return UPLOAD_PREFIX + token;
    }
}
