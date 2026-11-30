package jp.ac.jec.jecblog.controller;
import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.service.AdminCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/admin/comments") @RequiredArgsConstructor
public class AdminCommentController {
 private final AdminCommentService service;
 @GetMapping public AdminCommentPage list(@RequestParam(required=false) String q,@RequestParam(required=false) String author,
 @RequestParam(required=false) String article,@RequestParam(required=false) AdminCommentStatus status,
 @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){return service.list(q,author,article,status,page,size);}
 @GetMapping("/{id}") public AdminCommentDetail detail(@PathVariable long id,@RequestParam(defaultValue="0") int replyPage){return service.detail(id,replyPage);}
 @PatchMapping("/{id}/visibility") public AdminCommentResponse visibility(@PathVariable long id,@Valid @RequestBody AdminCommentVisibilityRequest request){return service.visibility(id,request.hidden());}
}
