package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.AdminTagPage;
import jp.ac.jec.jecblog.dto.AdminTagRequest;
import jp.ac.jec.jecblog.dto.AdminTagResponse;
import jp.ac.jec.jecblog.service.AdminTagService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

// ADMIN role is enforced for /api/admin/** in SecurityConfig.
@RestController
@RequestMapping("/api/admin/tags")
@RequiredArgsConstructor
public class AdminTagController {
    private final AdminTagService service;

    @GetMapping
    public AdminTagPage list(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(q, page, size);
    }

    @GetMapping("/{id}")
    public AdminTagResponse detail(@PathVariable long id) { return service.detail(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminTagResponse create(@Valid @RequestBody AdminTagRequest request) { return service.create(request); }

    @PutMapping("/{id}")
    public AdminTagResponse update(@PathVariable long id, @Valid @RequestBody AdminTagRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) { service.delete(id); }
}
