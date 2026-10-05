package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Article;
import jp.ac.jec.jecblog.entity.ArticleStatus;

public record ArticleResponse(Long id, String title, String content, ArticleStatus status,
                              AuthorResponse author, LocalDateTime createdAt, LocalDateTime updatedAt) {
    public record AuthorResponse(Long id, String displayName) {}

    public static ArticleResponse from(Article article) {
        return new ArticleResponse(article.getId(), article.getTitle(), article.getContent(), article.getStatus(),
                new AuthorResponse(article.getAuthor().getId(), article.getAuthor().getDisplayName()),
                article.getCreatedAt(), article.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "ArticleResponse[id=" + id + ", status=" + status + "]";
    }
}
