package jp.ac.jec.jecblog.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import lombok.*;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "jecblog_comments", schema = "dbo",
        indexes = @Index(name = "ix_jecblog_comments_article_created", columnList = "article_id,created_at,id"))
@Check(name = "ck_jecblog_comments_not_self", constraints = "parent_comment_id is null or parent_comment_id <> id")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Comment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_comments_article"))
    private Article article;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_comments_user"))
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_comment_id", updatable = false,
            foreignKey = @ForeignKey(name = "fk_jecblog_comments_parent"))
    private Comment parentComment;

    @Nationalized
    @Column(nullable = false, length = 2000)
    private String content;

    @Column(name = "is_hidden", nullable = false)
    private boolean hidden;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Comment(Article article, User user, Comment parentComment, String content) {
        this.article = article;
        this.user = user;
        this.parentComment = parentComment;
        this.content = content;
    }

    @Column(name = "admin_hidden_at")
    private LocalDateTime adminHiddenAt;

    public void setAdminHidden(boolean hidden) {
        adminHiddenAt = hidden ? LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS) : null;
    }

    public void hide() { hidden = true; }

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
