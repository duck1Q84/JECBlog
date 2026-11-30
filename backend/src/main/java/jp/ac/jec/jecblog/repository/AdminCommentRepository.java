package jp.ac.jec.jecblog.repository;
import java.util.Optional;
import jp.ac.jec.jecblog.entity.Comment;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
public interface AdminCommentRepository extends org.springframework.data.repository.Repository<Comment,Long> {
 @EntityGraph(attributePaths={"user","article","parentComment"})
 @Query("""
  select c from Comment c where
   (:q is null or c.content like :q escape '!') and
   (:author is null or c.user.displayName like :author escape '!') and
   (:article is null or c.article.title like :article escape '!') and
   (:state is null or (:state='DELETED' and c.hidden=true)
    or (:state='HIDDEN' and c.hidden=false and c.adminHiddenAt is not null)
    or (:state='VISIBLE' and c.hidden=false and c.adminHiddenAt is null))
  """)
 Page<Comment> search(String q,String author,String article,String state,Pageable pageable);
 @EntityGraph(attributePaths={"user","article","parentComment"})
 Optional<Comment> findById(Long id);
 @EntityGraph(attributePaths={"user","article","parentComment"})
 Page<Comment> findByParentCommentId(Long id,Pageable pageable);
}
