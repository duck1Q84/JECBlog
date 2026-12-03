package jp.ac.jec.jecblog.repository;

import java.util.Optional;
import jp.ac.jec.jecblog.dto.AdminTagResponse;
import jp.ac.jec.jecblog.entity.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface AdminTagRepository extends Repository<Tag, Long> {
    String SELECT = "select new jp.ac.jec.jecblog.dto.AdminTagResponse(t.id,t.name,t.slug,"
            + "(select count(a) from Article a join a.tags used where used.id=t.id and a.adminDeletedAt is null),"
            + "t.createdAt,t.updatedAt) from Tag t ";
    String FILTER = "where (:q is null or t.name like :q escape '!' or t.slug like :q escape '!')";

    @Query(value = SELECT + FILTER, countQuery = "select count(t) from Tag t " + FILTER)
    Page<AdminTagResponse> search(String q, Pageable pageable);

    @Query(SELECT + "where t.id=:id")
    Optional<AdminTagResponse> detail(Long id);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tag t where t.id=:id")
    Optional<Tag> lockById(Long id);

    // Removes the tag from every article, including admin-deleted ones, so the FK allows the delete.
    // Article rows (and their updated_at) are not touched.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM dbo.jecblog_article_tags WHERE tag_id = :id", nativeQuery = true)
    int detachFromArticles(Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Tag t where t.id=:id")
    int deleteTagById(Long id);
}
