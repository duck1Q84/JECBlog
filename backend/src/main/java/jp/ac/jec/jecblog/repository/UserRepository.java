package jp.ac.jec.jecblog.repository;

import java.util.Optional;
import jp.ac.jec.jecblog.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    // Stable lock anchor: no user deletion API exists. All admin mutations acquire it first.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findFirstByOrderByIdAsc();
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.id = :id")
    Optional<User> lockById(Long id);
    long countByRoleAndEnabledTrue(jp.ac.jec.jecblog.entity.Role role);
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);
}
