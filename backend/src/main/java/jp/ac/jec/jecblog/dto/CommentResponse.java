package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Comment;

public record CommentResponse(Long id, Long articleId, String content, Long parentCommentId,
                              CommentAuthorResponse author, boolean hidden,
                              LocalDateTime createdAt, LocalDateTime updatedAt) {
    public static CommentResponse from(Comment comment) {
        return new CommentResponse(comment.getId(), comment.getArticle().getId(),
                comment.isHidden() ? "[deleted]" : comment.getContent(),
                comment.getParentComment() == null ? null : comment.getParentComment().getId(),
                comment.isHidden() ? null : new CommentAuthorResponse(comment.getUser().getId(),
                        comment.getUser().getDisplayName(), comment.getUser().getAvatarUrl()),
                comment.isHidden(), comment.getCreatedAt(), comment.getUpdatedAt());
    }

    @Override
    public String toString() { return "CommentResponse[id=" + id + ", hidden=" + hidden + "]"; }
}
