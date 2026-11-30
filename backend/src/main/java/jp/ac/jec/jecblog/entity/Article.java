package jp.ac.jec.jecblog.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "jecblog_articles", schema = "dbo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Article {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Nationalized
    @Column(nullable = false, length = 200)
    private String title;
    @Lob
    @Nationalized
    @Column(nullable = false)
    private String content;
    @Nationalized
    @Column(name = "cover_image_url", length = 1000)
    private String coverImageUrl;

    public void setCoverImageUrl(String value) { this.coverImageUrl = value; }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArticleStatus status;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_articles_author"))
    private User author;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", foreignKey = @ForeignKey(name = "fk_jecblog_articles_category"))
    private Category category;
    @ManyToMany
    @JoinTable(name = "jecblog_article_tags", schema = "dbo",
            joinColumns = @JoinColumn(name = "article_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"),
            foreignKey = @ForeignKey(name = "fk_jecblog_article_tags_article"),
            inverseForeignKey = @ForeignKey(name = "fk_jecblog_article_tags_tag"),
            uniqueConstraints = @UniqueConstraint(name = "uk_jecblog_article_tags", columnNames = {"article_id", "tag_id"}))
    private java.util.Set<Tag> tags = new java.util.LinkedHashSet<>();

    public void classify(Category category, java.util.Set<Tag> tags) {
        this.category = category;
        this.tags.clear();
        this.tags.addAll(tags);
        updatedAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
    // Admin-only soft deletion; not an author delete and not a third publication status.
    @Column(name = "admin_deleted_at")
    private LocalDateTime adminDeletedAt;
    public void adminDelete() { adminDeletedAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS); }
    public void changePublicationStatus(ArticleStatus status) { this.status = status; }

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Article(String title, String content, ArticleStatus status, User author) {
        this.title = title;
        this.content = content;
        this.status = status;
        this.author = author;
    }

    public void update(String title, String content, ArticleStatus status) {
        this.title = title;
        this.content = content;
        this.status = status;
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
