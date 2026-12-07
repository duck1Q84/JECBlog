package jp.ac.jec.jecblog.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the reset link after the token is committed, on another thread so that the request
 * takes about the same time whether or not the email is registered.
 * Without MAIL_HOST (local development) the link is written to the backend log instead.
 */
@Component
public class PasswordResetMailer {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);
    private static final DateTimeFormatter JST = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm");

    private final ObjectProvider<JavaMailSender> senders;
    private final String host;
    private final String from;
    private final String username;
    private final String frontendBaseUrl;

    public PasswordResetMailer(ObjectProvider<JavaMailSender> senders,
                               @Value("${spring.mail.host:}") String host,
                               @Value("${app.mail.from:}") String from,
                               @Value("${spring.mail.username:}") String username,
                               @Value("${app.frontend-base-url}") String frontendBaseUrl) {
        this.senders = senders;
        this.host = host;
        this.from = from;
        this.username = username;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    @Async
    @TransactionalEventListener
    public void send(PasswordResetRequested event) {
        String link = link(event.token());
        JavaMailSender sender = senders.getIfAvailable();
        if (host.isBlank() || sender == null) {
            log.warn("MAIL_HOST is not set; password reset email was NOT sent. Development link for {}: {}",
                    mask(event.email()), link);
            return;
        }
        var message = new SimpleMailMessage();
        String sendFrom = from.isBlank() ? username : from;
        if (!sendFrom.isBlank()) message.setFrom(sendFrom);
        message.setTo(event.email());
        message.setSubject("【JECBlog】パスワード再設定のご案内");
        message.setText(body(event.displayName(), link, event.expiresAt()
                .atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.of("Asia/Tokyo")).format(JST)));
        try {
            sender.send(message);
            log.info("Password reset email sent to {}", mask(event.email()));
        } catch (MailException exception) {
            // Never log the link or the SMTP credentials; the user can request a new email.
            log.error("Password reset email to {} failed: {}", mask(event.email()), exception.getClass().getSimpleName());
        }
    }

    String link(String token) {
        return frontendBaseUrl + "/password/reset?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    static String body(String displayName, String link, String expiresJst) {
        return displayName + " 様\n\n"
                + "JECBlog のパスワード再設定のお申し込みを受け付けました。\n"
                + "以下のリンクを開き、新しいパスワードを設定してください。\n\n"
                + link + "\n\n"
                + "有効期限：" + expiresJst + "（日本時間）まで・1回のみ有効\n\n"
                + "このメールに心当たりがない場合は、何もせずに破棄してください。パスワードは変更されません。\n\n"
                + "JECBlog\n";
    }

    static String mask(String email) {
        int at = email.indexOf('@');
        return at <= 1 ? "***" + email.substring(Math.max(at, 0)) : email.charAt(0) + "***" + email.substring(at);
    }
}
