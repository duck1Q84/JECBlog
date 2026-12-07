package jp.ac.jec.jecblog.exception;

/** Unknown, malformed, expired, used or superseded reset links all look the same to the client. */
public class PasswordResetException extends RuntimeException {
    public PasswordResetException() {
        super("Reset link is invalid or expired");
    }
}
