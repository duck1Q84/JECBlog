package jp.ac.jec.jecblog.service;

import java.sql.SQLException;
import jp.ac.jec.jecblog.dto.RegisterRequest;
import jp.ac.jec.jecblog.dto.UserResponse;
import jp.ac.jec.jecblog.entity.User;
import jp.ac.jec.jecblog.exception.DuplicateEmailException;
import jp.ac.jec.jecblog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new DuplicateEmailException();
        }
        User user = new User(request.email(), passwordEncoder.encode(request.password()), request.displayName());
        try {
            // Flush inside this transaction so concurrent duplicate inserts become HTTP 409.
            return UserResponse.from(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                // SQL Server unique-key errors and H2's unique-key SQLState.
                // Email is the only client-supplied unique key on this insert.
                if (cause instanceof SQLException sql &&
                        (sql.getErrorCode() == 2601 || sql.getErrorCode() == 2627 ||
                                "23505".equals(sql.getSQLState()))) {
                    throw new DuplicateEmailException();
                }
            }
            throw exception;
        }
    }
}
