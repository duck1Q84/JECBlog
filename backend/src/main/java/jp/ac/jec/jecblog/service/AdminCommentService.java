package jp.ac.jec.jecblog.service;
import jakarta.persistence.*;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.entity.Comment;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.exception.CommentNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class AdminCommentService {
 private final AdminCommentRepository overview;
 private final CommentRepository comments;
 private final ArticleRepository articles;
 @PersistenceContext private EntityManager entityManager;
 public AdminCommentPage list(String q,String author,String article,AdminCommentStatus status,int page,int size) {
  checkPage(page,size);
  return page(overview.search(pattern(q),pattern(author),pattern(article),status==null?null:status.name(),
   PageRequest.of(page,size,Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id")))));
 }
 public AdminCommentDetail detail(long id,int replyPage) {
  checkPage(replyPage,20);Comment c=find(id);
  var parent=c.getParentComment()==null?null:AdminCommentResponse.from(find(c.getParentComment().getId()));
  return new AdminCommentDetail(AdminCommentResponse.from(c),parent,page(overview.findByParentCommentId(id,
   PageRequest.of(replyPage,20,Sort.by(Sort.Order.asc("createdAt"),Sort.Order.asc("id"))))));
 }
 @Transactional public AdminCommentResponse visibility(long id,boolean hidden) {
  Comment c=find(id);
  // Same parent lock as author deletion/replies/article deletion; re-read after waiting.
  articles.findByIdForUpdate(c.getArticle().getId()).orElseThrow(CommentNotFoundException::new);
  entityManager.refresh(c);
  if(c.isHidden())throw new ResponseStatusException(HttpStatus.CONFLICT);
  if((c.getAdminHiddenAt()!=null)!=hidden){c.setAdminHidden(hidden);comments.flush();}
  return AdminCommentResponse.from(c);
 }
 private Comment find(long id){if(id<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);return overview.findById(id).orElseThrow(CommentNotFoundException::new);}
 private void checkPage(int page,int size){if(page<0||size<1||size>100||(long)page*size>Integer.MAX_VALUE)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
 private String pattern(String s){if(s==null||s.isBlank())return null;if(s.length()>200)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);return "%"+s.strip().replace("!","!!").replace("%","!%").replace("_","!_").replace("[","![")+"%";}
 private AdminCommentPage page(Page<Comment> p){return new AdminCommentPage(p.map(AdminCommentResponse::from).getContent(),p.getTotalElements(),p.getTotalPages(),p.getNumber(),p.getSize());}
}
