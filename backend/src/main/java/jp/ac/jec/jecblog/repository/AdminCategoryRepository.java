package jp.ac.jec.jecblog.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import jp.ac.jec.jecblog.dto.AdminCategoryResponse;
import jp.ac.jec.jecblog.entity.Article;
import jp.ac.jec.jecblog.entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface AdminCategoryRepository extends Repository<Category, Long> {
    String SELECT = "select new jp.ac.jec.jecblog.dto.AdminCategoryResponse(c.id,c.name,c.slug,c.description,"
            + "(select count(a) from Article a where a.category.id=c.id and a.adminDeletedAt is null),"
            + "c.createdAt,c.updatedAt) from Category c ";
    String FILTER = "where (:q is null or c.name like :q escape '!' or c.slug like :q escape '!')";

    @Query(value = SELECT + FILTER, countQuery = "select count(c) from Category c " + FILTER)
    Page<AdminCategoryResponse> search(String q, Pageable pageable);

    @Query(SELECT + "where c.id=:id")
    Optional<AdminCategoryResponse> detail(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.id=:id")
    Optional<Category> lockById(Long id);

    // Every article in the category, including drafts and admin-deleted ones (the FK covers them all).
    @Query("select a.id from Article a where a.category.id=:id order by a.id")
    List<Long> articleIds(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.id in :ids order by a.id")
    List<Article> lockArticles(Collection<Long> ids);

    // By primary key, so SQL Server does not scan (and wait on) unrelated article rows.
    // Bulk JPQL leaves updated_at unchanged: the authors did not edit these articles.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Article a set a.category = :target where a.id in :ids")
    int moveArticles(Collection<Long> ids, Category target);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Category c where c.id=:id")
    int deleteCategoryById(Long id);
}
