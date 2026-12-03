package jp.ac.jec.jecblog.entity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import lombok.*;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "jecblog_categories", schema = "dbo", uniqueConstraints = {
    @UniqueConstraint(name = "uk_jecblog_categories_name", columnNames = "name"),
    @UniqueConstraint(name = "uk_jecblog_categories_slug", columnNames = "slug")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotBlank @Size(max = 100) @Nationalized
    @Column(nullable = false, length = 100)
    private String name;
    @NotBlank @Size(max = 100) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*")
    @Column(nullable = false, length = 100)
    private String slug;
    @Size(max = 1000) @Nationalized
    @Column(length = 1000)
    private String description;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Category(String name, String slug, String description) {
        this.name = name == null ? null : name.strip();
        this.slug = slug == null ? null : slug.strip().toLowerCase(Locale.ROOT);
        this.description = description;
    }
    public void update(String name, String slug, String description) {
        this.name = name == null ? null : name.strip();
        this.slug = slug == null ? null : slug.strip().toLowerCase(Locale.ROOT);
        this.description = description;
    }
    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        updatedAt = createdAt;
    }
    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
