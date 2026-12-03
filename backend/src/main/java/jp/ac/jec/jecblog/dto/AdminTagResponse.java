package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;

/** articleCount: articles using the tag, published or draft, excluding admin-deleted ones. */
public record AdminTagResponse(Long id, String name, String slug, long articleCount,
        LocalDateTime createdAt, LocalDateTime updatedAt) {}
