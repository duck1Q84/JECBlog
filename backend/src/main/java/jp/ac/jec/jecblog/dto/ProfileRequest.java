package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.*;
import java.net.URI;

public record ProfileRequest(@NotBlank @Size(max = 100) String displayName,
                             @Size(max = 1000) String bio,
                             @Size(max = 500) String avatarUrl) {
    public ProfileRequest {
        displayName = displayName == null ? null : displayName.strip();
        bio = bio == null ? null : bio.strip();
        avatarUrl = avatarUrl == null || avatarUrl.isBlank() ? null : avatarUrl.strip();
    }
    @AssertTrue(message = "Avatar URL must be an absolute HTTP or HTTPS URL without credentials")
    public boolean isAvatarUrlValid() {
        if (avatarUrl == null) return true;
        try {
            URI uri = URI.create(avatarUrl);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
