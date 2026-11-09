package jp.ac.jec.jecblog.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "jecblog_article_views", schema = "dbo",
        indexes = @Index(name = "ix_jecblog_article_views_article_created", columnList = "article_id,created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArticleView {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_article_views_article"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Article article;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ArticleView(Article article) { this.article = article; }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
