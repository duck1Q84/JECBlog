package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;

/** articleCount: articles using the category, published or draft, excluding admin-deleted ones. */
public record AdminCategoryResponse(Long id, String name, String slug, String description, long articleCount,
        LocalDateTime createdAt, LocalDateTime updatedAt) {}
