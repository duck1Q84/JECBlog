package jp.ac.jec.jecblog.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import jp.ac.jec.jecblog.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.*;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** Scalar lookup: does not load the token entity before it is read under lock. */
    @Query("select t.user.id from PasswordResetToken t where t.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PasswordResetToken t where t.tokenHash = :tokenHash")
    Optional<PasswordResetToken> lockByTokenHash(String tokenHash);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    @Modifying(flushAutomatically = true)
    @Query("update PasswordResetToken t set t.usedAt = :now where t.user.id = :userId and t.usedAt is null")
    int invalidateUnused(Long userId, LocalDateTime now);

    @Modifying
    @Query("delete from PasswordResetToken t where t.createdAt < :before")
    int deleteCreatedBefore(LocalDateTime before);
}
