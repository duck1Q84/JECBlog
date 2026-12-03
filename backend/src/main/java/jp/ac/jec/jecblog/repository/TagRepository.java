package jp.ac.jec.jecblog.repository;
import java.util.List;
import jp.ac.jec.jecblog.entity.Tag;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface TagRepository extends JpaRepository<Tag, Long> {
    java.util.Optional<Tag> findByName(String name);
    java.util.Optional<Tag> findBySlug(String slug);
    // Locked like the admin tag delete so a concurrent delete either finishes first (TAG_NOT_FOUND)
    // or waits until the article's article_tags rows are committed and then detaches them.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tag t where t.id in :ids order by t.id")
    List<Tag> lockAllByIds(@Param("ids") java.util.Collection<Long> ids);
    java.util.List<Tag> findByIdGreaterThanOrderByIdAsc(Long id, org.springframework.data.domain.Pageable pageable);
    @Query("""
            select t from Tag t order by
              (select count(a) from Article a join a.tags used
               where a.adminDeletedAt is null and used.id = t.id and a.status = :published) desc, t.id
            """)
    List<Tag> findByPublishedUsage(@Param("published") ArticleStatus published);
}
