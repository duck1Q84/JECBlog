package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.*;

public record CommentRequest(@NotBlank @Size(max = 2000) String content,
                             @Positive Long parentCommentId) {
    public CommentRequest {
        content = content == null ? null : content.strip();
    }

    @Override
    public String toString() { return "CommentRequest[redacted]"; }
}
