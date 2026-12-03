package jp.ac.jec.jecblog.exception;

/** 409 for duplicate category/tag names or slugs. The code tells the client which field conflicts. */
public class ClassificationConflictException extends RuntimeException {
    private final String code;

    public ClassificationConflictException(String code) {
        super(code);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
