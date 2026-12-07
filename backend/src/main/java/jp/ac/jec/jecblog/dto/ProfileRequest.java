package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.*;

public record ProfileRequest(@NotBlank @Size(max = 100) String displayName,
                             @Size(max = 1000) String bio,
                             @Size(max = 500) String avatarUrl) {
    public ProfileRequest {
        displayName = displayName == null ? null : displayName.strip();
        bio = bio == null ? null : bio.strip();
        avatarUrl = avatarUrl == null || avatarUrl.isBlank() ? null : avatarUrl.strip();
    }
    @AssertTrue(message = "Avatar URL must be an absolute HTTP or HTTPS URL without credentials, or an uploaded image")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isAvatarUrlValid() {
        return jp.ac.jec.jecblog.validation.ImageUrls.isAllowed(avatarUrl);
    }
}
