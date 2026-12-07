package jp.ac.jec.jecblog.service;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class PasswordResetMailerTests {
    @SuppressWarnings("unchecked")
    ObjectProvider<JavaMailSender> provider(JavaMailSender sender) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        return provider;
    }

    @Test void withoutMailHostTheLinkIsLoggedForLocalDevelopmentAndNothingIsSent(CapturedOutput output) {
        JavaMailSender sender = mock(JavaMailSender.class);
        var mailer = new PasswordResetMailer(provider(sender), "", "", "", "http://localhost:5173/");
        mailer.send(new PasswordResetRequested("alice@example.com", "Alice", "abc_DEF-123", LocalDateTime.of(2026, 12, 7, 1, 0)));
        verify(sender, never()).send(any(SimpleMailMessage.class));
        assertThat(output).contains("http://localhost:5173/password/reset?token=abc_DEF-123")
                .contains("a***@example.com").doesNotContain("alice@example.com");
    }

    @Test void usesUsernameAsSenderWhenFromIsBlankAndShowsExpiryInJst() {
        JavaMailSender sender = mock(JavaMailSender.class);
        var mailer = new PasswordResetMailer(provider(sender), "smtp.example.com", "", "account@example.com", "https://blog.test");
        mailer.send(new PasswordResetRequested("bob@example.com", "Bob", "tok", LocalDateTime.of(2026, 12, 7, 15, 30)));
        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().getFrom()).isEqualTo("account@example.com");
        assertThat(captor.getValue().getText()).contains("https://blog.test/password/reset?token=tok")
                .contains("2026/12/08 00:30（日本時間）");
    }

    @Test void masksEmailAddresses() {
        assertThat(PasswordResetMailer.mask("alice@example.com")).isEqualTo("a***@example.com");
        assertThat(PasswordResetMailer.mask("a@example.com")).isEqualTo("***@example.com");
    }
}
