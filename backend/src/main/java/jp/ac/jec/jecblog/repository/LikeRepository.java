package jp.ac.jec.jecblog.repository;

import jp.ac.jec.jecblog.entity.Like;
import jp.ac.jec.jecblog.entity.LikeId;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface LikeRepository extends JpaRepository<Like, LikeId> {
    long countByIdArticleId(Long articleId);

    @Modifying
    @Query("delete from ArticleLike l where l.id.articleId = :articleId")
    int deleteForArticle(@Param("articleId") Long articleId);
}
