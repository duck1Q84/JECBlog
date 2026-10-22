package jp.ac.jec.jecblog.repository;

import java.util.List;
import java.util.Optional;
import jp.ac.jec.jecblog.entity.Comment;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    @EntityGraph(attributePaths = {"user", "parentComment"})
    List<Comment> findByArticleIdOrderByCreatedAtAscIdAsc(Long articleId);

    Optional<Comment> findByIdAndArticleId(Long id, Long articleId);

    // Only used when deleting the entire article, never for soft-deleting a comment.
    @Modifying
    @Query("update Comment c set c.parentComment = null where c.article.id = :articleId")
    int detachParentsForArticle(@Param("articleId") Long articleId);

    @Modifying
    @Query("delete from Comment c where c.article.id = :articleId")
    int deleteForArticle(@Param("articleId") Long articleId);
}
