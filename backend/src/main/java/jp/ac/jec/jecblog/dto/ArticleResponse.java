package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Article;
import jp.ac.jec.jecblog.entity.ArticleStatus;

public record ArticleResponse(Long id, String title, String content, ArticleStatus status,
                              AuthorResponse author, LocalDateTime createdAt, LocalDateTime updatedAt, CategoryResponse category, java.util.List<TagResponse> tags, String coverImageUrl) {
    public record AuthorResponse(Long id, String displayName) {}

    public static ArticleResponse from(Article article) {
        return new ArticleResponse(article.getId(), article.getTitle(), article.getContent(), article.getStatus(),
                new AuthorResponse(article.getAuthor().getId(), article.getAuthor().getDisplayName()),
                article.getCreatedAt(), article.getUpdatedAt(),
                article.getCategory() == null ? null : CategoryResponse.from(article.getCategory()),
                article.getTags().stream().sorted(java.util.Comparator.comparing(jp.ac.jec.jecblog.entity.Tag::getId))
                        .map(TagResponse::from).toList(), article.getCoverImageUrl());
    }

    @Override
    public String toString() {
        return "ArticleResponse[id=" + id + ", status=" + status + "]";
    }
}
