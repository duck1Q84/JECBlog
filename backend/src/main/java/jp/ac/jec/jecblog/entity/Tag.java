package jp.ac.jec.jecblog.entity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import lombok.*;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "jecblog_tags", schema = "dbo", uniqueConstraints = {
    @UniqueConstraint(name = "uk_jecblog_tags_name", columnNames = "name"),
    @UniqueConstraint(name = "uk_jecblog_tags_slug", columnNames = "slug")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tag {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotBlank @Size(max = 100) @Nationalized
    @Column(nullable = false, length = 100)
    private String name;
    @NotBlank @Size(max = 100) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*")
    @Column(nullable = false, length = 100)
    private String slug;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Tag(String name, String slug) {
        this.name = name == null ? null : name.strip();
        this.slug = slug == null ? null : slug.strip().toLowerCase(Locale.ROOT);
    }
    public void rename(String name, String slug) {
        this.name = name == null ? null : name.strip();
        this.slug = slug == null ? null : slug.strip().toLowerCase(Locale.ROOT);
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
