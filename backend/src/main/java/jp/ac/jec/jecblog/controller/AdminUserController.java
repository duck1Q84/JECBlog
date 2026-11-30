package jp.ac.jec.jecblog.controller;
import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.entity.Role;
import jp.ac.jec.jecblog.service.AdminUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {
    private final AdminUserService service;
    @GetMapping public AdminUserPage list(@RequestParam(required=false) String q, @RequestParam(required=false) Role role,
        @RequestParam(required=false) String enabled, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size) {
        if (enabled!=null && !enabled.equals("true") && !enabled.equals("false"))
            throw new jp.ac.jec.jecblog.exception.AdminUserException(400,"INVALID_REQUEST");
        return service.list(q,role,enabled==null?null:Boolean.valueOf(enabled),page,size);
    }
    @GetMapping("/{id}") public AdminUserResponse detail(@PathVariable long id) { return service.detail(id); }
    @PatchMapping("/{id}/role") public AdminUserResponse role(@PathVariable long id, @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AdminRoleRequest request) {
        return service.change(Long.parseLong(jwt.getSubject()),version(jwt),id,request.role(),null);
    }
    @PatchMapping("/{id}/status") public AdminUserResponse status(@PathVariable long id, @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AdminStatusRequest request) {
        return service.change(Long.parseLong(jwt.getSubject()),version(jwt),id,null,request.enabled());
    }
    private long version(Jwt jwt) { Object value=jwt.getClaims().get("authVersion"); return value instanceof Number n ? n.longValue() : 0; }
}
