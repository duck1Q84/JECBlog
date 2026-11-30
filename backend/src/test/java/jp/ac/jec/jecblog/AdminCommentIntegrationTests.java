package jp.ac.jec.jecblog;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:admin_comments;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS dbo")
@AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class AdminCommentIntegrationTests {
 @Autowired MockMvc mvc; @Autowired UserRepository users; @Autowired ArticleRepository articles;
 @Autowired CommentRepository comments; @Autowired AdminCommentService service; @Autowired AdminDashboardService dashboard;
 @Autowired JwtService jwt; @Autowired ArticleService ordinary;
 User admin,author; Article article; Comment parent,reply; String token,userToken;
 @BeforeEach void setup(){admin=new User("admin@example.test","unused-test-hash","Admin");admin.changeRole(Role.ADMIN);users.saveAndFlush(admin);author=users.saveAndFlush(new User("author@example.test","unused-test-hash","Writer"));token=jwt.issue(admin);userToken=jwt.issue(author);article=articles.saveAndFlush(new Article("Public","Body",ArticleStatus.PUBLISHED,author));parent=comments.saveAndFlush(new Comment(article,author,null,"Secret parent"));reply=comments.saveAndFlush(new Comment(article,author,parent,"Child reply"));}
 String path(){return "/api/admin/comments/"+parent.getId();}
 @Test void permissionsAllEndpoints()throws Exception{
  for(String t:java.util.List.of("",userToken)){int code=t.isEmpty()?401:403;
   mvc.perform(get("/api/admin/comments").header("Authorization",t.isEmpty()?"":"Bearer "+t)).andExpect(status().is(code));
   mvc.perform(get(path()).header("Authorization",t.isEmpty()?"":"Bearer "+t)).andExpect(status().is(code));
   mvc.perform(patch(path()+"/visibility").header("Authorization",t.isEmpty()?"":"Bearer "+t).contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":true}")).andExpect(status().is(code));}
  mvc.perform(get("/api/admin/comments").header("Authorization","Bearer "+token)).andExpect(status().isOk());
  mvc.perform(get(path()).header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.comment.author.passwordHash").doesNotExist()).andExpect(jsonPath("$.comment.author.email").doesNotExist()).andExpect(jsonPath("$.replies.totalElements").value(1));
  mvc.perform(get("/api/admin/comments/"+reply.getId()).header("Authorization","Bearer "+token)).andExpect(jsonPath("$.parent.id").value(parent.getId()));
 }
 @Test void hideRedactsPublicAndPreservesChildrenAndBody()throws Exception{
  mvc.perform(patch(path()+"/visibility").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":true}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("HIDDEN"));
  mvc.perform(get("/api/articles/"+article.getId()+"/comments")).andExpect(status().isOk()).andExpect(jsonPath("$[0].content").value("[hidden]")).andExpect(jsonPath("$[0].author").isEmpty()).andExpect(jsonPath("$[0].adminHidden").value(true)).andExpect(jsonPath("$[1].content").value("Child reply")).andExpect(jsonPath("$[1].parentCommentId").value(parent.getId()));
  assertThat(parent.getContent()).isEqualTo("Secret parent");assertThat(comments.count()).isEqualTo(2);
  assertThat(service.detail(parent.getId(),0).comment().content()).isEqualTo("Secret parent");
  mvc.perform(post("/api/articles/"+article.getId()+"/comments").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"No\",\"parentCommentId\":"+parent.getId()+"}")).andExpect(status().isNotFound());
 }
 @Test void restoreAndRepeatedOperationsAreIdempotent()throws Exception{
  service.visibility(parent.getId(),true);var timestamp=parent.getAdminHiddenAt();service.visibility(parent.getId(),true);assertThat(parent.getAdminHiddenAt()).isEqualTo(timestamp);
  mvc.perform(patch(path()+"/visibility").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VISIBLE"));
  service.visibility(parent.getId(),false);
  mvc.perform(get("/api/articles/"+article.getId()+"/comments")).andExpect(jsonPath("$[0].content").value("Secret parent"));
 }
 @Test void authorDeletedCannotBeRestoredOrHidden()throws Exception{
  service.visibility(parent.getId(),true);
  mvc.perform(delete("/api/comments/"+parent.getId()).header("Authorization","Bearer "+userToken)).andExpect(status().isNoContent());
  for(boolean hidden:java.util.List.of(true,false))mvc.perform(patch(path()+"/visibility").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":"+hidden+"}")).andExpect(status().isConflict());
  mvc.perform(get("/api/articles/"+article.getId()+"/comments")).andExpect(jsonPath("$[0].content").value("[deleted]")).andExpect(jsonPath("$[1].content").value("Child reply"));
  assertThat(service.detail(parent.getId(),0).comment().status().name()).isEqualTo("DELETED");
 }
 @Test void searchStatusPaginationAndOrdering()throws Exception{
  service.visibility(parent.getId(),true);
  mvc.perform(get("/api/admin/comments").header("Authorization","Bearer "+token).param("q","Secret").param("author","Writer").param("article","Public").param("status","HIDDEN")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
  mvc.perform(get("/api/admin/comments").header("Authorization","Bearer "+token).param("size","1")).andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.content[0].id").value(reply.getId())).andExpect(jsonPath("$.totalPages").value(2));
  assertThat(service.list(null,null,null,jp.ac.jec.jecblog.dto.AdminCommentStatus.VISIBLE,0,10).totalElements()).isEqualTo(1);
  parent.hide();comments.flush();assertThat(service.list(null,null,null,jp.ac.jec.jecblog.dto.AdminCommentStatus.DELETED,0,10).totalElements()).isEqualTo(1);
  assertThat(service.list("%",null,null,null,0,10).totalElements()).isZero();
 }
 @Test void deletedArticleBlockedPublicButAdminCanInspectAndStatsUnchanged()throws Exception{
  article.adminDelete();articles.flush();service.visibility(parent.getId(),true);reply.hide();comments.flush();
  mvc.perform(get("/api/articles/"+article.getId()+"/comments")).andExpect(status().isNotFound());
  mvc.perform(post("/api/articles/"+article.getId()+"/comments").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"No\"}")).andExpect(status().isNotFound());
  mvc.perform(get(path()).header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.comment.articleDeleted").value(true));assertThat(dashboard.get().totalComments()).isEqualTo(2);
 }
 @Test void popularityExcludesAdminHiddenComments(){
  var other=articles.saveAndFlush(new Article("Other","Body",ArticleStatus.PUBLISHED,author));
  comments.saveAndFlush(new Comment(other,author,null,"Visible"));
  assertThat(ordinary.browse("",null,java.util.List.of(),"popular",0,10).content().get(0).id()).isEqualTo(article.getId());
  service.visibility(parent.getId(),true);service.visibility(reply.getId(),true);
  assertThat(ordinary.browse("",null,java.util.List.of(),"popular",0,10).content().get(0).id()).isEqualTo(other.getId());
  assertThat(dashboard.get().totalComments()).isEqualTo(3);
 }
 @Test void disabledAdminAndInvalidRequests()throws Exception{
  for(String value:java.util.List.of("{}","{\"hidden\":null}"))mvc.perform(patch(path()+"/visibility").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(value)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/admin/comments").header("Authorization","Bearer "+token).param("status","OTHER")).andExpect(status().isBadRequest());
  mvc.perform(get("/api/admin/comments").header("Authorization","Bearer "+token).param("page","-1")).andExpect(status().isBadRequest());
  mvc.perform(get("/api/admin/comments/999999").header("Authorization","Bearer "+token)).andExpect(status().isNotFound());
  admin.changeEnabled(false);users.flush();mvc.perform(patch(path()+"/visibility").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":true}")).andExpect(status().isUnauthorized());
 }
}
