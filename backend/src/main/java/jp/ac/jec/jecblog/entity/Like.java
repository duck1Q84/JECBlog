package jp.ac.jec.jecblog.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import lombok.*;

@Entity(name = "ArticleLike")
@Table(name = "jecblog_likes", schema = "dbo",
        indexes = @Index(name = "ix_jecblog_likes_article", columnList = "article_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Like {
    @EmbeddedId
    private LikeId id;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_likes_user"))
    private User user;

    @MapsId("articleId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_likes_article"))
    private Article article;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Like(User user, Article article) {
        this.id = new LikeId(user.getId(), article.getId());
        this.user = user;
        this.article = article;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
