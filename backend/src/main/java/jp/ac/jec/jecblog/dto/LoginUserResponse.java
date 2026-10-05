package jp.ac.jec.jecblog.dto;

import jp.ac.jec.jecblog.entity.Role;
import jp.ac.jec.jecblog.entity.User;

public record LoginUserResponse(Long id, String email, String displayName, Role role) {
    public static LoginUserResponse from(User user) {
        return new LoginUserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }
}
