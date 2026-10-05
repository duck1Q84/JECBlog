package jp.ac.jec.jecblog.controller;
import java.util.List;
import jp.ac.jec.jecblog.dto.TagResponse;
import jp.ac.jec.jecblog.service.TagService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/tags")
@RequiredArgsConstructor
public class TagController {
    private final TagService service;
    @GetMapping
    public List<TagResponse> list() { return service.list(); }
    @GetMapping("/{id}")
    public TagResponse get(@PathVariable Long id) { return service.get(id); }
}
