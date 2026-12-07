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
@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:admin_articles;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS dbo")
@AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class AdminArticleIntegrationTests {
 @Autowired MockMvc mvc; @Autowired UserRepository users; @Autowired ArticleRepository articles;
 @Autowired CategoryRepository categories; @Autowired TagRepository tags; @Autowired LikeRepository likes;
 @Autowired CommentRepository comments; @Autowired ArticleViewRepository views;
 @Autowired AdminArticleService service; @Autowired AdminDashboardService dashboard; @Autowired ArticleService ordinary;
 @Autowired JwtService jwt; @Autowired jakarta.persistence.EntityManager em;
 User admin,author; Article draft,published; String token,userToken;
 @BeforeEach void setup(){admin=new User("admin@example.test","unused-test-hash","Admin");admin.changeRole(Role.ADMIN);users.saveAndFlush(admin);author=users.saveAndFlush(new User("author@example.test","unused-test-hash","Writer"));token=jwt.issue(admin);userToken=jwt.issue(author);draft=articles.saveAndFlush(new Article("Draft","# Private body",ArticleStatus.DRAFT,author));published=articles.saveAndFlush(new Article("Public","Body",ArticleStatus.PUBLISHED,author));}
 @Test void permissionsAndDraftDetailNoView()throws Exception{
  mvc.perform(get("/api/admin/articles")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/articles").header("Authorization","Bearer "+userToken)).andExpect(status().isForbidden());
  mvc.perform(get("/api/admin/articles/"+draft.getId()).header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.content").value("# Private body")).andExpect(jsonPath("$.author.email").doesNotExist()).andExpect(jsonPath("$.author.passwordHash").doesNotExist());
  assertThat(views.count()).isZero();
  mvc.perform(put("/api/articles/"+draft.getId()).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Attempt\",\"content\":\"body\",\"status\":\"PUBLISHED\"}")).andExpect(status().isForbidden());
  mvc.perform(get("/api/articles/"+draft.getId()).header("Authorization","Bearer "+token)).andExpect(status().isNotFound());
  mvc.perform(delete("/api/articles/"+draft.getId()).header("Authorization","Bearer "+token)).andExpect(status().isForbidden());
  mvc.perform(delete("/api/admin/articles/"+draft.getId()).header("Authorization","Bearer "+userToken)).andExpect(status().isForbidden());
  mvc.perform(patch("/api/admin/articles/"+draft.getId()+"/status").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PUBLISHED\"}")).andExpect(status().isForbidden());
 }
 @Test void searchFiltersAndPaging(){
  var c=categories.saveAndFlush(new Category("Backend","backend","test"));published.classify(c,java.util.Set.of());articles.flush();
  assertThat(service.list("Writer",null,null,"newest",0,1).totalElements()).isEqualTo(2);
  assertThat(service.list("Public",ArticleStatus.PUBLISHED,c.getId(),"newest",0,10).content()).hasSize(1);
  assertThat(service.list(null,ArticleStatus.DRAFT,c.getId(),"newest",0,10).content()).isEmpty();
  assertThat(service.list(null,null,null,"newest",0,1).content().get(0).id()).isEqualTo(published.getId());
  assertThat(service.list(null,null,null,"oldest",0,1).content().get(0).id()).isEqualTo(draft.getId());
  assertThat(service.list(null,null,null,"newest",1,1).content().get(0).id()).isEqualTo(draft.getId());
  assertThat(service.list("%",null,null,"newest",0,10).content()).isEmpty();
 }
 @Test void invalidParametersAndMissing()throws Exception{
  for(String q:java.util.List.of("status=DELETED","sort=bad","page=-1","size=101","categoryId=0"))mvc.perform(get("/api/admin/articles?"+q).header("Authorization","Bearer "+token)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/admin/articles/999999").header("Authorization","Bearer "+token)).andExpect(status().isNotFound());
  for(String body:java.util.List.of("{}","{\"status\":\"HIDDEN\"}","{\"status\":0}","{\"status\":\"DRAFT\",\"content\":\"changed\"}"))mvc.perform(patch("/api/admin/articles/"+published.getId()+"/status").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
 }
 @Test void publishAndStopPreserveContentAndAuthor()throws Exception{
  mvc.perform(patch("/api/admin/articles/"+draft.getId()+"/status").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PUBLISHED\"}")).andExpect(status().isOk());
  assertThat(draft.getContent()).isEqualTo("# Private body");assertThat(draft.getAuthor().getId()).isEqualTo(author.getId());
  assertThat(dashboard.get().publishedArticles()).isEqualTo(2);
  service.status(draft.getId(),ArticleStatus.DRAFT);assertThat(dashboard.get().draftArticles()).isEqualTo(1);
 }
 @Test void deleteRetainsAllRelationsAndBlocksOrdinaryAccess()throws Exception{
  var c=categories.saveAndFlush(new Category("Backend","backend","test"));var t=tags.saveAndFlush(new Tag("Java","java"));published.classify(c,java.util.Set.of(t));
  likes.saveAndFlush(new Like(author,published));var comment=comments.saveAndFlush(new Comment(published,author,null,"Retained"));views.saveAndFlush(new ArticleView(published));
  mvc.perform(delete("/api/admin/articles/"+published.getId()).header("Authorization","Bearer "+token)).andExpect(status().isNoContent());
  assertThat(articles.existsById(published.getId())).isTrue();assertThat(likes.count()).isEqualTo(1);assertThat(comments.count()).isEqualTo(1);assertThat(views.count()).isEqualTo(1);assertThat(categories.count()).isEqualTo(1);assertThat(tags.count()).isEqualTo(1);assertThat(published.getTags()).hasSize(1);
  for(String path:java.util.List.of("/api/articles/"+published.getId(),"/api/articles/"+published.getId()+"/likes/count","/api/articles/"+published.getId()+"/comments"))mvc.perform(get(path)).andExpect(status().isNotFound());
  mvc.perform(post("/api/articles/"+published.getId()+"/likes").header("Authorization","Bearer "+userToken)).andExpect(status().isNotFound());
  mvc.perform(post("/api/articles/"+published.getId()+"/comments").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"new\"}")).andExpect(status().isNotFound());
  mvc.perform(delete("/api/comments/"+comment.getId()).header("Authorization","Bearer "+userToken)).andExpect(status().isNotFound());
  mvc.perform(delete("/api/articles/"+published.getId()).header("Authorization","Bearer "+userToken)).andExpect(status().isNotFound());
  assertThat(ordinary.browse("",null,java.util.List.of(),"newest",0,10).totalElements()).isZero();
  assertThat(ordinary.search("Public",0,10,author.getId()).totalElements()).isZero();
  assertThat(ordinary.mine(author.getId(),0,10).totalElements()).isEqualTo(1);
  assertThat(ordinary.list(null)).isEmpty();
  mvc.perform(put("/api/articles/"+published.getId()).header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Attempt\",\"content\":\"body\",\"status\":\"PUBLISHED\"}")).andExpect(status().isNotFound());
  assertThat(dashboard.get().totalComments()).isEqualTo(1);
 }
 @Test void deletedCannotRestoreAndDashboardAgrees()throws Exception{
  service.delete(published.getId());
  assertThat(service.detail(published.getId()).adminDeletedAt()).isNotNull();
  assertThat(service.list(null,null,null,"newest",0,10).totalElements()).isEqualTo(1);
  assertThat(dashboard.get().totalArticles()).isEqualTo(1);assertThat(dashboard.get().publishedArticles()).isZero();assertThat(dashboard.get().recentArticles()).extracting(a->a.id()).containsExactly(draft.getId());
  mvc.perform(patch("/api/admin/articles/"+published.getId()+"/status").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PUBLISHED\"}")).andExpect(status().isConflict());
  mvc.perform(delete("/api/admin/articles/"+published.getId()).header("Authorization","Bearer "+token)).andExpect(status().isConflict());
 }
 @Test void deletedListShowsOnlyAdminDeletedArticlesForReview()throws Exception{
  var c=categories.saveAndFlush(new Category("Backend","backend","test"));
  var older=articles.saveAndFlush(new Article("Older removed","Body",ArticleStatus.PUBLISHED,author));older.classify(c,java.util.Set.of());articles.flush();
  service.delete(older.getId());service.delete(draft.getId());
  // Deterministic deletion times: the draft was deleted after the other article.
  em.createNativeQuery("update dbo.jecblog_articles set admin_deleted_at = ? where id = ?").setParameter(1,java.time.LocalDateTime.of(2026,12,1,0,0)).setParameter(2,older.getId()).executeUpdate();
  em.createNativeQuery("update dbo.jecblog_articles set admin_deleted_at = ? where id = ?").setParameter(1,java.time.LocalDateTime.of(2026,12,2,0,0)).setParameter(2,draft.getId()).executeUpdate();
  em.clear();
  // The normal list is unchanged: deleted articles stay out of it.
  assertThat(service.list(null,null,null,"newest",0,10).content()).extracting(a->a.id()).containsExactly(published.getId());
  var deleted=service.list(null,null,null,true,"newest",0,10);
  assertThat(deleted.content()).extracting(a->a.id()).containsExactly(older.getId(),draft.getId());
  assertThat(deleted.content()).allSatisfy(a->{assertThat(a.adminDeletedAt()).isNotNull();assertThat(a.content()).isNull();});
  assertThat(service.list(null,null,null,true,"deleted",0,10).content()).extracting(a->a.id()).containsExactly(draft.getId(),older.getId());
  assertThat(service.list(null,null,null,true,"deleted",0,10).content().get(1).adminDeletedAt()).isEqualTo(java.time.LocalDateTime.of(2026,12,1,0,0));
  // Same filters as the normal list; status is the status the article had when it was deleted.
  assertThat(service.list("Older",null,null,true,"newest",0,10).content()).extracting(a->a.id()).containsExactly(older.getId());
  assertThat(service.list(null,null,c.getId(),true,"newest",0,10).content()).extracting(a->a.id()).containsExactly(older.getId());
  assertThat(service.list(null,ArticleStatus.DRAFT,null,true,"newest",0,10).content()).extracting(a->a.id()).containsExactly(draft.getId());
  assertThat(service.list(null,null,null,true,"newest",1,1).content()).extracting(a->a.id()).containsExactly(draft.getId());
  mvc.perform(get("/api/admin/articles?deleted=true&sort=deleted").header("Authorization","Bearer "+token)).andExpect(status().isOk())
   .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.content[0].id").value(draft.getId()))
   .andExpect(jsonPath("$.content[0].adminDeletedAt").isNotEmpty()).andExpect(jsonPath("$.content[0].status").value("DRAFT"))
   .andExpect(jsonPath("$.content[0].author.email").doesNotExist());
  mvc.perform(get("/api/admin/articles?deleted=true")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/articles?deleted=true").header("Authorization","Bearer "+userToken)).andExpect(status().isForbidden());
  for(String q:java.util.List.of("sort=deleted","deleted=maybe","deleted=true&sort=bad"))mvc.perform(get("/api/admin/articles?"+q).header("Authorization","Bearer "+token)).andExpect(status().isBadRequest());
  // Still read-only: no restore, no status change.
  mvc.perform(patch("/api/admin/articles/"+draft.getId()+"/status").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PUBLISHED\"}")).andExpect(status().isConflict());
 }
 @Test void disabledAdminRejected()throws Exception{admin.changeEnabled(false);users.flush();mvc.perform(delete("/api/admin/articles/"+draft.getId()).header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());assertThat(draft.getAdminDeletedAt()).isNull();}
}
