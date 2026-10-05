package jp.ac.jec.jecblog.repository;
import jp.ac.jec.jecblog.entity.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
public interface TagRepository extends JpaRepository<Tag, Long> {}
