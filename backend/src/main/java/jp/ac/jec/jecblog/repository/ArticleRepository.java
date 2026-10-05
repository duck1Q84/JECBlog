package jp.ac.jec.jecblog.repository;

import java.util.List;
import java.util.Optional;
import jp.ac.jec.jecblog.entity.Article;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ArticleRepository extends JpaRepository<Article, Long> {
    @Query("""
            select a from Article a join fetch a.author
            where a.status = :published or a.author.id = :viewerId
            order by a.createdAt desc, a.id desc
            """)
    List<Article> findVisible(@Param("published") ArticleStatus published, @Param("viewerId") Long viewerId);

    @Override
    @EntityGraph(attributePaths = "author")
    Optional<Article> findById(Long id);
}
