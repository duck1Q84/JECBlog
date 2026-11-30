package jp.ac.jec.jecblog.dto;
import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Comment;
public record AdminCommentResponse(Long id, String content, CommentAuthorResponse author,
 Long articleId, String articleTitle, String articleStatus, boolean articleDeleted,
 Long parentCommentId, AdminCommentStatus status, LocalDateTime createdAt, LocalDateTime updatedAt,
 LocalDateTime adminHiddenAt) {
 @Override public String toString(){return "AdminCommentResponse[id="+id+", status="+status+"]";}
 public static AdminCommentResponse from(Comment c) {
  return new AdminCommentResponse(c.getId(),c.isHidden()?"このコメントは削除されました。":c.getContent(),
   new CommentAuthorResponse(c.getUser().getId(),c.getUser().getDisplayName(),c.getUser().getAvatarUrl()),
   c.getArticle().getId(),c.getArticle().getTitle(),c.getArticle().getStatus().name(),c.getArticle().getAdminDeletedAt()!=null,
   c.getParentComment()==null?null:c.getParentComment().getId(),
   c.isHidden()?AdminCommentStatus.DELETED:c.getAdminHiddenAt()!=null?AdminCommentStatus.HIDDEN:AdminCommentStatus.VISIBLE,
   c.getCreatedAt(),c.getUpdatedAt(),c.getAdminHiddenAt());
 }
}
