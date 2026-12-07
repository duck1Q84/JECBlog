package jp.ac.jec.jecblog.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Image bytes uploaded by a user. Served publicly by its random token, never by id. */
@Entity
@Table(name = "jecblog_images", schema = "dbo",
        uniqueConstraints = @UniqueConstraint(name = "uk_jecblog_images_token", columnNames = "token"),
        indexes = @Index(name = "ix_jecblog_images_owner_created", columnList = "owner_id,created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UploadedImage {
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32, updatable = false)
    private String token;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_images_owner"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @Column(name = "content_type", nullable = false, length = 20, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    // Plain byte binding (not Blob); longer than 8000 bytes, so SQL Server uses varbinary(max).
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARBINARY)
    @Column(nullable = false, length = MAX_BYTES, updatable = false)
    private byte[] data;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public UploadedImage(String token, User owner, String contentType, byte[] data) {
        this.token = token;
        this.owner = owner;
        this.contentType = contentType;
        this.data = data;
        this.sizeBytes = data.length;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
