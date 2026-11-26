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
    public List<TagResponse> list(@RequestParam(defaultValue = "id") String sort,
            @RequestParam(required = false) String q) { return q == null ? service.list(sort) : service.search(q); }
    // Idempotent creation: both new and reused tags return 200 with the same DTO.
    @PostMapping
    public TagResponse create(@jakarta.validation.Valid @RequestBody jp.ac.jec.jecblog.dto.TagRequest request) {
        return service.create(request);
    }
    @GetMapping("/{id}")
    public TagResponse get(@PathVariable Long id) { return service.get(id); }
}
