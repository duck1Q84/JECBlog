package jp.ac.jec.jecblog.repository;
import java.util.List;
import jp.ac.jec.jecblog.entity.Tag;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface TagRepository extends JpaRepository<Tag, Long> {
    java.util.Optional<Tag> findByName(String name);
    java.util.List<Tag> findByIdGreaterThanOrderByIdAsc(Long id, org.springframework.data.domain.Pageable pageable);
    @Query("""
            select t from Tag t order by
              (select count(a) from Article a join a.tags used
               where a.adminDeletedAt is null and used.id = t.id and a.status = :published) desc, t.id
            """)
    List<Tag> findByPublishedUsage(@Param("published") ArticleStatus published);
}
