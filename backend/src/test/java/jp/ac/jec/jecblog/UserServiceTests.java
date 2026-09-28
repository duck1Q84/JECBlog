package jp.ac.jec.jecblog;

import java.sql.SQLException;
import jp.ac.jec.jecblog.dto.RegisterRequest;
import jp.ac.jec.jecblog.exception.DuplicateEmailException;
import jp.ac.jec.jecblog.repository.UserRepository;
import jp.ac.jec.jecblog.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserServiceTests {
    @ParameterizedTest
    @ValueSource(ints = {2601, 2627})
    void concurrentSqlServerUniqueViolationBecomesDuplicateEmail(int errorCode) {
        UserRepository repository = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode("TestPass123!")).thenReturn("hashed");
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("constraint",
                new SQLException("internal database details", "23000", errorCode)));
        var service = new UserService(repository, encoder);
        assertThatThrownBy(() -> service.register(new RegisterRequest("race@example.com", "TestPass123!", "Student")))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessage("Email is already registered");
    }

    @Test
    void unrelatedDatabaseFailureIsNotMisreportedAsDuplicateEmail() {
        UserRepository repository = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        var failure = new DataIntegrityViolationException("other constraint");
        when(repository.saveAndFlush(any())).thenThrow(failure);
        assertThatThrownBy(() -> new UserService(repository, encoder)
                .register(new RegisterRequest("test@example.com", "TestPass123!", "Student")))
                .isSameAs(failure);
    }
}
