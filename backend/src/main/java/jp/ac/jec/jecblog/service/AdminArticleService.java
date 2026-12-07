package jp.ac.jec.jecblog.service;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.exception.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class AdminArticleService {
 private final AdminArticleRepository overview;
 private final ArticleRepository articles;
 public AdminArticlePage list(String q,ArticleStatus status,Long categoryId,String sort,int page,int size) {
  return list(q,status,categoryId,false,sort,page,size);
 }
 /** deleted=true lists only admin-deleted articles (read-only review); sort "deleted" = newest deletion first. */
 public AdminArticlePage list(String q,ArticleStatus status,Long categoryId,boolean deleted,String sort,int page,int size) {
  var sorts=deleted?java.util.List.of("newest","oldest","updated","deleted"):java.util.List.of("newest","oldest","updated");
  if(page<0||size<1||size>100||(long)page*size>Integer.MAX_VALUE||q!=null&&q.length()>200||categoryId!=null&&categoryId<1||!sorts.contains(sort))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  String pattern=q==null||q.isBlank()?null:"%"+q.strip().replace("!","!!").replace("%","!%").replace("_","!_").replace("[","![")+"%";
  Sort order=sort.equals("deleted")?Sort.by(Sort.Order.desc("adminDeletedAt"),Sort.Order.desc("id")):sort.equals("oldest")?Sort.by(Sort.Order.asc("createdAt"),Sort.Order.asc("id")):Sort.by(Sort.Order.desc(sort.equals("updated")?"updatedAt":"createdAt"),Sort.Order.desc("id"));
  var pageable=PageRequest.of(page,size,order);
  var result=deleted?overview.searchDeleted(pattern,status,categoryId,pageable):overview.search(pattern,status,categoryId,pageable);
  return new AdminArticlePage(result.map(a->AdminArticleResponse.from(a,false)).getContent(),result.getTotalElements(),result.getTotalPages(),page,size);
 }
 public AdminArticleResponse detail(long id) { validId(id); return AdminArticleResponse.from(articles.findById(id).orElseThrow(ArticleNotFoundException::new),true); }
 @Transactional public AdminArticleResponse status(long id,ArticleStatus status) {
  var a=lock(id); a.changePublicationStatus(status);articles.flush();return AdminArticleResponse.from(a,true);
 }
 @Transactional public void delete(long id) { var a=lock(id);a.adminDelete();articles.flush(); }
 private Article lock(long id) {
  validId(id);var a=articles.findByIdForUpdate(id).orElseThrow(ArticleNotFoundException::new);
  if(a.getAdminDeletedAt()!=null)throw new AdminArticleException();return a;
 }
 private void validId(long id) { if(id<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST); }
}
