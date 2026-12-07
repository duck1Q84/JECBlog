package jp.ac.jec.jecblog.repository;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import jp.ac.jec.jecblog.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    // Article saves take this row lock so an admin category delete cannot interleave with them.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.id = :id")
    Optional<Category> lockById(Long id);
}
