package jp.ac.jec.jecblog.repository;
import jp.ac.jec.jecblog.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;
import org.springframework.data.domain.*;
public interface AdminArticleRepository extends Repository<Article,Long> {
 String CONDITIONS="(:q is null or a.title like :q escape '!' or a.author.displayName like :q escape '!') and (:status is null or a.status=:status) and (:categoryId is null or a.category.id=:categoryId)";
 String FILTER="where a.adminDeletedAt is null and "+CONDITIONS;
 // Admin-deleted articles stay in the table (soft delete); this lists only them, for review.
 String DELETED_FILTER="where a.adminDeletedAt is not null and "+CONDITIONS;
 @EntityGraph(attributePaths={"author","category"})
 @Query(value="select a from Article a "+FILTER,countQuery="select count(a) from Article a "+FILTER)
 Page<Article> search(String q,ArticleStatus status,Long categoryId,Pageable pageable);
 @EntityGraph(attributePaths={"author","category"})
 @Query(value="select a from Article a "+DELETED_FILTER,countQuery="select count(a) from Article a "+DELETED_FILTER)
 Page<Article> searchDeleted(String q,ArticleStatus status,Long categoryId,Pageable pageable);
}
