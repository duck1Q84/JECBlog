package jp.ac.jec.jecblog;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.MediaType;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:admin_users_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS dbo")
@AutoConfigureMockMvc @ActiveProfiles("test")
class AdminUserIntegrationTests {
 @Autowired MockMvc mvc; @Autowired UserRepository users; @Autowired ArticleRepository articles;
 @Autowired AdminUserService service; @Autowired JwtService jwt; @Autowired PasswordEncoder encoder;
 @Autowired ObjectMapper mapper;
 User admin, ordinary; String adminToken, userToken; String password=UUID.randomUUID().toString();
 @BeforeEach void prepare(){admin=make("Admin",Role.ADMIN);ordinary=make("Ordinary",Role.USER);adminToken=jwt.issue(admin);userToken=jwt.issue(ordinary);}
 @AfterEach void clean(){articles.deleteAll();users.deleteAll();}
 User make(String name,Role role){var u=new User(name.toLowerCase(Locale.ROOT)+UUID.randomUUID()+"@example.test",encoder.encode(password),name);u.changeRole(role);return users.saveAndFlush(u);}
 org.springframework.test.web.servlet.ResultActions patchUser(String token,long id,String operation,Object value)throws Exception{
  return mvc.perform(patch("/api/admin/users/"+id+"/"+operation).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of(operation.equals("role")?"role":"enabled",value))));
 }
 @Test void authorizationAndSensitiveFields()throws Exception{
  mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/users").header("Authorization","Bearer "+userToken)).andExpect(status().isForbidden());
  patchUser(userToken,ordinary.getId(),"role","ADMIN").andExpect(status().isForbidden());
  mvc.perform(get("/api/admin/users").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].passwordHash").doesNotExist()).andExpect(jsonPath("$.content[0].authVersion").doesNotExist());
  mvc.perform(get("/api/admin/users/"+ordinary.getId()).header("Authorization","Bearer "+adminToken)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(ordinary.getEmail())).andExpect(jsonPath("$.passwordHash").doesNotExist());
 }
 @Test void searchFilterPaginationAndArticleCount()throws Exception{
  articles.saveAndFlush(new Article("Draft","body",ArticleStatus.DRAFT,ordinary));articles.saveAndFlush(new Article("Published","body",ArticleStatus.PUBLISHED,ordinary));
  var page=service.list("Ordinary",Role.USER,true,0,1);assertThat(page.totalElements()).isEqualTo(1);assertThat(page.content().get(0).articleCount()).isEqualTo(2);
  assertThat(service.list(null,null,null,0,1).totalElements()).isEqualTo(2);
  assertThat(service.list(null,null,null,1,1).content()).hasSize(1);
  assertThat(service.list("%",null,null,0,10).content()).isEmpty();
  patchUser(adminToken,ordinary.getId(),"status",false).andExpect(status().isOk());
  assertThat(service.list(null,Role.USER,false,0,10).content()).hasSize(1);
 }
 @Test void invalidInputsAndNotFound()throws Exception{
  for(String query:List.of("page=-1","size=101","role=ROOT","enabled=invalid","enabled=yes","page=2147483647&size=100","q="+"a".repeat(101)))mvc.perform(get("/api/admin/users?"+query).header("Authorization","Bearer "+adminToken)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/admin/users/999999").header("Authorization","Bearer "+adminToken)).andExpect(status().isNotFound());
  patchUser(adminToken,ordinary.getId(),"role","ROOT").andExpect(status().isBadRequest());
  mvc.perform(patch("/api/admin/users/"+ordinary.getId()+"/status").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content("{}" )).andExpect(status().isBadRequest());
 }
 @Test void promoteDemoteAndOldTokensNeverRevive()throws Exception{
  patchUser(adminToken,ordinary.getId(),"role","ADMIN").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+userToken)).andExpect(status().isUnauthorized());
  String elevated=jwt.issue(users.findById(ordinary.getId()).orElseThrow());
  patchUser(adminToken,ordinary.getId(),"role","USER").andExpect(status().isOk());
  mvc.perform(get("/api/admin/dashboard").header("Authorization","Bearer "+elevated)).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+userToken)).andExpect(status().isUnauthorized());
 }
 @Test void selfAndLastAdminProtected()throws Exception{
  patchUser(adminToken,admin.getId(),"role","USER").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SELF_ADMIN_CHANGE"));
  patchUser(adminToken,admin.getId(),"status",false).andExpect(status().isConflict());
  assertThat(users.countByRoleAndEnabledTrue(Role.ADMIN)).isEqualTo(1);
 }
 @Test void disabledLoginAndTokenRejectThenReenableRequiresNewLogin()throws Exception{
  patchUser(adminToken,ordinary.getId(),"status",false).andExpect(status().isOk());
  var login=post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("email",ordinary.getEmail(),"password",password)));
  mvc.perform(login).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+userToken)).andExpect(status().isUnauthorized());
  patchUser(adminToken,ordinary.getId(),"status",true).andExpect(status().isOk());
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+userToken)).andExpect(status().isUnauthorized());
  mvc.perform(login).andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isString());
 }
 @Test void strictPayloadRejectsExtraFieldsAndCoercion()throws Exception{
  for(String body:List.of("{\"enabled\":\"false\"}","{\"enabled\":true,\"role\":\"ADMIN\"}","{\"enabled\":0}","{\"enabled\":null}"))
   mvc.perform(patch("/api/admin/users/"+ordinary.getId()+"/status").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
  mvc.perform(patch("/api/admin/users/"+ordinary.getId()+"/role").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content("{\"role\":1}")).andExpect(status().isBadRequest());
  assertThat(users.findById(ordinary.getId()).orElseThrow().getRole()).isEqualTo(Role.USER);
 }
 @Test void disabledAdminCannotUseTokenAndNoopPreservesToken()throws Exception{
  patchUser(adminToken,ordinary.getId(),"status",true).andExpect(status().isOk());
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+userToken)).andExpect(status().isOk());
  var second=make("SecondAdmin",Role.ADMIN);var token=jwt.issue(second);
  patchUser(adminToken,second.getId(),"status",false).andExpect(status().isOk());
  mvc.perform(get("/api/admin/users").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
  patchUser(adminToken,second.getId(),"status",true).andExpect(status().isOk());
  mvc.perform(get("/api/admin/users").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
 }
 @Test void staleActorVersionRejectedInsideTransaction(){
  var second=make("SecondAdmin",Role.ADMIN);long old=second.getAuthVersion();
  service.change(admin.getId(),admin.getAuthVersion(),second.getId(),null,false);
  service.change(admin.getId(),admin.getAuthVersion(),second.getId(),null,true);
  assertThatThrownBy(()->service.change(second.getId(),old,ordinary.getId(),Role.ADMIN,null))
   .isInstanceOf(jp.ac.jec.jecblog.exception.AdminUserException.class).hasMessage("UNAUTHORIZED");
 }
 @Test void concurrentCrossDemotionLeavesOneActiveAdmin()throws Exception{ concurrentChange("role","USER"); }
 @Test void concurrentCrossDisableLeavesOneActiveAdmin()throws Exception{ concurrentChange("status",false); }
 void concurrentChange(String operation,Object value)throws Exception{
  var other=make("SecondAdmin",Role.ADMIN);String otherToken=jwt.issue(other);
  var gate=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
  try {
   var first=pool.submit(()->{gate.await();return patchUser(adminToken,other.getId(),operation,value).andReturn().getResponse().getStatus();});
   var second=pool.submit(()->{gate.await();return patchUser(otherToken,admin.getId(),operation,value).andReturn().getResponse().getStatus();});
   gate.countDown();int a=first.get(15,TimeUnit.SECONDS),b=second.get(15,TimeUnit.SECONDS);
   assertThat(List.of(a,b)).contains(200);assertThat(a==200&&b==200).isFalse();
   assertThat(users.countByRoleAndEnabledTrue(Role.ADMIN)).isEqualTo(1);
  }finally{pool.shutdownNow();}
 }
}
