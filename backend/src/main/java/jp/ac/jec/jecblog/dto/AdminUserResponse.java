package jp.ac.jec.jecblog.dto;
import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Role;
public record AdminUserResponse(Long id, String displayName, String email, Role role, boolean enabled,
        String bio, String avatarUrl, LocalDateTime createdAt, long articleCount) {}
