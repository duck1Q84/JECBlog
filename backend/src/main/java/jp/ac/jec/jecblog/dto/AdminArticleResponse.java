package jp.ac.jec.jecblog.dto;
import java.time.LocalDateTime;
import java.util.List;
import jp.ac.jec.jecblog.entity.*;
public record AdminArticleResponse(Long id,String title,String content,ArticleStatus status,
        ArticleResponse.AuthorResponse author,CategoryResponse category,List<TagResponse> tags,
        String coverImageUrl,LocalDateTime createdAt,LocalDateTime updatedAt,LocalDateTime adminDeletedAt) {
    public static AdminArticleResponse from(Article a, boolean detail) {
        return new AdminArticleResponse(a.getId(),a.getTitle(),detail?a.getContent():null,a.getStatus(),
            new ArticleResponse.AuthorResponse(a.getAuthor().getId(),a.getAuthor().getDisplayName()),
            a.getCategory()==null?null:CategoryResponse.from(a.getCategory()),
            detail?a.getTags().stream().sorted(java.util.Comparator.comparing(Tag::getId)).map(TagResponse::from).toList():List.of(),
            a.getCoverImageUrl(),a.getCreatedAt(),a.getUpdatedAt(),a.getAdminDeletedAt());
    }
}
