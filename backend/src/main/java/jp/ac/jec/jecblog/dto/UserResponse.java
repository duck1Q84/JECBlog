package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;
import jp.ac.jec.jecblog.entity.Role;
import jp.ac.jec.jecblog.entity.User;

public record UserResponse(Long id, String email, String displayName, Role role,
                           LocalDateTime createdAt, LocalDateTime updatedAt, String bio, String avatarUrl) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getRole(), user.getCreatedAt(), user.getUpdatedAt(), user.getBio(), user.getAvatarUrl());
    }
}
