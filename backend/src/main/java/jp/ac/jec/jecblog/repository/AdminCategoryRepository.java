package jp.ac.jec.jecblog.repository;

import java.util.Optional;
import jp.ac.jec.jecblog.dto.AdminCategoryResponse;
import jp.ac.jec.jecblog.entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
}
