package jp.ac.jec.jecblog.exception;

/** 409 for category/tag conflicts. The code tells the client which field or rule conflicts. */
public class ClassificationConflictException extends RuntimeException {
    private final String code;

    public ClassificationConflictException(String code) {
        this(code, "Name or slug is already in use");
    }

    public ClassificationConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
