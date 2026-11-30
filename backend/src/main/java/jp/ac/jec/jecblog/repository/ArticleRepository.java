package jp.ac.jec.jecblog.repository;

import java.util.List;
import java.util.Optional;
import jp.ac.jec.jecblog.entity.Article;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ArticleRepository extends JpaRepository<Article, Long>, ArticleBrowseRepository {
    @EntityGraph(attributePaths = {"author", "category", "tags"})
    @Query("""
            select a from Article a join fetch a.author
            where a.adminDeletedAt is null and (a.status = :published or a.author.id = :viewerId)
            order by a.createdAt desc, a.id desc
            """)
    List<Article> findVisible(@Param("published") ArticleStatus published, @Param("viewerId") Long viewerId);

    // Fetch only to-one associations here: collection fetching would break database pagination.
    @EntityGraph(attributePaths = {"author", "category"})
    @Query(value = """
            select a from Article a
            where a.adminDeletedAt is null and (a.status = :published or a.author.id = :viewerId)
              and (a.title like :keyword escape '!' or a.content like :keyword escape '!')
            order by a.createdAt desc, a.id desc
            """, countQuery = """
            select count(a) from Article a
            where a.adminDeletedAt is null and (a.status = :published or a.author.id = :viewerId)
              and (a.title like :keyword escape '!' or a.content like :keyword escape '!')
            """)
    org.springframework.data.domain.Page<Article> searchVisible(
            @Param("keyword") String keyword, @Param("published") ArticleStatus published,
            @Param("viewerId") Long viewerId, org.springframework.data.domain.Pageable pageable);

    @EntityGraph(attributePaths = {"author", "category"})
    @Query(value="select a from Article a where a.author.id=:authorId and a.adminDeletedAt is null order by a.createdAt desc,a.id desc",
        countQuery="select count(a) from Article a where a.author.id=:authorId and a.adminDeletedAt is null")
    org.springframework.data.domain.Page<Article> findByAuthorIdOrderByCreatedAtDescIdDesc(
            Long authorId, org.springframework.data.domain.Pageable pageable);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.id = :id")
    Optional<Article> findByIdForUpdate(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"author", "category", "tags"})
    Optional<Article> findById(Long id);
}
