package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.*;
import jp.ac.jec.jecblog.entity.ArticleStatus;

public record ArticleRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 100000) String content,
        @NotNull ArticleStatus status) {
    public ArticleRequest {
        title = title == null ? null : title.strip();
    }

    @Override
    public String toString() {
        return "ArticleRequest[redacted]";
    }
}
