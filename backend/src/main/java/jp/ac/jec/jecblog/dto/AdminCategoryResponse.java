package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;

/**
 * articleCount: articles using the category, published or draft, excluding admin-deleted ones.
 * fallback: the 「その他」 category that receives articles of deleted categories; it cannot be deleted or renamed.
 */
public record AdminCategoryResponse(Long id, String name, String slug, String description, long articleCount,
        LocalDateTime createdAt, LocalDateTime updatedAt, boolean fallback) {
    /** JPQL projection constructor; the service sets fallback. */
    public AdminCategoryResponse(Long id, String name, String slug, String description, long articleCount,
            LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, name, slug, description, articleCount, createdAt, updatedAt, false);
    }

    public AdminCategoryResponse withFallback(boolean value) {
        return new AdminCategoryResponse(id, name, slug, description, articleCount, createdAt, updatedAt, value);
    }
}
