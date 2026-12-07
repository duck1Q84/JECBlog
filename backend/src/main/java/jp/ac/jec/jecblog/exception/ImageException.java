package jp.ac.jec.jecblog.exception;

import org.springframework.http.HttpStatus;

public class ImageException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ImageException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
