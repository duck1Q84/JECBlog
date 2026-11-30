package jp.ac.jec.jecblog.service;

import java.util.Collection;
import java.util.List;
import jp.ac.jec.jecblog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Invoked only after the resource server has verified the JWT. No role cache. */
@Service
@RequiredArgsConstructor
public class CurrentUserAuthorities {
    private final UserRepository users;

    @Transactional(readOnly = true)
    public Collection<GrantedAuthority> resolve(Jwt jwt) {
        var user = users.findById(Long.valueOf(jwt.getSubject())).orElseThrow(this::invalidToken);
        Object version = jwt.getClaims().get("authVersion");
        boolean versionMatches = version == null ? user.getAuthVersion() == 0
                : version instanceof Number n && n.longValue() == user.getAuthVersion() && n.doubleValue() == n.longValue();
        if (!user.isEnabled() || !versionMatches || !user.getEmail().equals(jwt.getClaimAsString("email"))
                || !user.getRole().name().equals(jwt.getClaimAsString("role"))) {
            // Both promotion and demotion invalidate the previous role snapshot.
            throw invalidToken();
        }
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    private OAuth2AuthenticationException invalidToken() {
        return new OAuth2AuthenticationException(new OAuth2Error("invalid_token", "Invalid token", null));
    }
}
