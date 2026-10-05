package jp.ac.jec.jecblog.dto;
import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Category;
public record CategoryResponse(Long id, String name, String slug, String description, LocalDateTime createdAt, LocalDateTime updatedAt) {
    public static CategoryResponse from(Category value) {
        return new CategoryResponse(value.getId(), value.getName(), value.getSlug(), value.getDescription(), value.getCreatedAt(), value.getUpdatedAt());
    }
}
