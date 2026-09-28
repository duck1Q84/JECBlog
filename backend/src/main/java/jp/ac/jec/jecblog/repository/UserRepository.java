package jp.ac.jec.jecblog.repository;

import jp.ac.jec.jecblog.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmail(String email);
}
