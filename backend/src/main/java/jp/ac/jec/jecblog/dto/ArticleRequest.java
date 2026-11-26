package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.*;
import jp.ac.jec.jecblog.entity.ArticleStatus;

public record ArticleRequest(
        @NotBlank @Size(max = 50) String title,
        @NotBlank @Size(max = 100000) String content,
        @NotNull ArticleStatus status,
        @Positive Long categoryId,
        @Size(max = 20) java.util.List<@NotNull @Positive Long> tagIds,
        @Size(max = 1000) String coverImageUrl) {
    public ArticleRequest {
        title = title == null ? null : title.strip();
        coverImageUrl = coverImageUrl == null || coverImageUrl.isBlank() ? null : coverImageUrl.strip();
        tagIds = tagIds == null ? java.util.List.of() : tagIds;
    }

    @AssertTrue(message = "Invalid image URL")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isCoverImageUrlValid() {
        if (coverImageUrl == null) return true;
        try {
            var uri = new java.net.URI(coverImageUrl);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null
                    && !coverImageUrl.contains("\\");
        } catch (java.net.URISyntaxException e) { return false; }
    }

    @Override
    public String toString() {
        return "ArticleRequest[redacted]";
    }
}
