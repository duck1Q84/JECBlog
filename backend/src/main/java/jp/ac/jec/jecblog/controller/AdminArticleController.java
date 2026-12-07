package jp.ac.jec.jecblog.controller;
import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import jp.ac.jec.jecblog.service.AdminArticleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/admin/articles") @RequiredArgsConstructor
public class AdminArticleController {
 private final AdminArticleService service;
 @GetMapping public AdminArticlePage list(@RequestParam(required=false) String q,@RequestParam(required=false) ArticleStatus status,
  @RequestParam(required=false) Long categoryId,@RequestParam(defaultValue="false") boolean deleted,@RequestParam(defaultValue="newest") String sort,
  @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){return service.list(q,status,categoryId,deleted,sort,page,size);}
 @GetMapping("/{id}") public AdminArticleResponse detail(@PathVariable long id){return service.detail(id);}
 @PatchMapping("/{id}/status") public AdminArticleResponse status(@PathVariable long id,@Valid @RequestBody AdminArticleStatusRequest request){return service.status(id,request.status());}
 @DeleteMapping("/{id}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
 public void delete(@PathVariable long id){service.delete(id);}
}
