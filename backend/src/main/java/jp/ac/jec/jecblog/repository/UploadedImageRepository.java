package jp.ac.jec.jecblog.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import jp.ac.jec.jecblog.entity.UploadedImage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadedImageRepository extends JpaRepository<UploadedImage, Long> {
    Optional<UploadedImage> findByToken(String token);
    long countByOwnerIdAndCreatedAtAfter(Long ownerId, LocalDateTime since);
}
