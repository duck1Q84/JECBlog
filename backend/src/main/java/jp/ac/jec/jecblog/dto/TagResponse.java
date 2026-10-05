package jp.ac.jec.jecblog.dto;
import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Tag;
public record TagResponse(Long id, String name, String slug, LocalDateTime createdAt, LocalDateTime updatedAt) {
    public static TagResponse from(Tag value) {
        return new TagResponse(value.getId(), value.getName(), value.getSlug(), value.getCreatedAt(), value.getUpdatedAt());
    }
}
