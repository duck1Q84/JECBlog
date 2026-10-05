package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.*;
import jp.ac.jec.jecblog.entity.ArticleStatus;

public record ArticleRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 100000) String content,
        @NotNull ArticleStatus status,
        @Positive Long categoryId,
        @Size(max = 50) java.util.List<@NotNull @Positive Long> tagIds) {
    public ArticleRequest {
        title = title == null ? null : title.strip();
        tagIds = tagIds == null ? java.util.List.of() : tagIds;
    }

    @Override
    public String toString() {
        return "ArticleRequest[redacted]";
    }
}
