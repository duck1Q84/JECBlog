package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import jp.ac.jec.jecblog.service.TagNames;

public record AdminCategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 100) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") String slug,
        @Size(max = 1000) String description) {
    public AdminCategoryRequest {
        name = name == null ? null : TagNames.display(name);
        slug = slug == null ? null : slug.strip().toLowerCase(Locale.ROOT);
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
