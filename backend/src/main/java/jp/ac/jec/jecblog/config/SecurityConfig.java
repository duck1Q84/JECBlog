package jp.ac.jec.jecblog.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jp.ac.jec.jecblog.dto.ApiError;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.*;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper,
                                           JwtAuthenticationConverter converter) throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setStatus(401);
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            mapper.writeValue(response.getOutputStream(), ApiError.of("UNAUTHORIZED", "Authentication required"));
        };
        AccessDeniedHandler forbidden = (request, response, exception) -> {
            response.setStatus(403);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            mapper.writeValue(response.getOutputStream(), ApiError.of("FORBIDDEN", "Access denied"));
        };
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(paths.matcher("/api/admin"), paths.matcher("/api/admin/**")).hasRole("ADMIN")
                        .requestMatchers(paths.matcher(HttpMethod.POST, "/api/auth/register"),
                                paths.matcher(HttpMethod.POST, "/api/auth/login"),
                                paths.matcher(HttpMethod.POST, "/api/auth/password-reset/request"),
                                paths.matcher(HttpMethod.POST, "/api/auth/password-reset/verify"),
                                paths.matcher(HttpMethod.POST, "/api/auth/password-reset/confirm")).permitAll()
                        .requestMatchers(paths.matcher(HttpMethod.GET, "/api/articles"),
                                paths.matcher(HttpMethod.GET, "/api/articles/{id}"),
                                paths.matcher(HttpMethod.GET, "/api/articles/search"),
                                paths.matcher(HttpMethod.GET, "/api/articles/ranking"),
                                paths.matcher(HttpMethod.GET, "/api/articles/{articleId}/likes/count"),
                                paths.matcher(HttpMethod.GET, "/api/articles/{articleId}/comments")).permitAll()
                        .requestMatchers(paths.matcher(HttpMethod.GET, "/api/categories"),
                                paths.matcher(HttpMethod.GET, "/api/categories/{id}"),
                                paths.matcher(HttpMethod.GET, "/api/tags"),
                                paths.matcher(HttpMethod.GET, "/api/tags/{id}"),
                                paths.matcher(HttpMethod.GET, "/api/images/{token}")).permitAll()
                        .requestMatchers(paths.matcher(HttpMethod.POST, "/api/tags")).authenticated()
                        .requestMatchers(paths.matcher("/api/categories"), paths.matcher("/api/categories/**"),
                                paths.matcher("/api/tags"), paths.matcher("/api/tags/**")).denyAll()
                        .anyRequest().authenticated())
                // API authentication uses only an explicit Authorization header, never session cookies.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                // Installs Spring Security's BearerTokenAuthenticationFilter and JwtAuthenticationProvider.
                .oauth2ResourceServer(resource -> resource
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .build();
    }
}
