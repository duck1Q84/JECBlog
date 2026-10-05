package jp.ac.jec.jecblog.exception;

public class ClassificationNotFoundException extends RuntimeException {
    private final String code;

    public ClassificationNotFoundException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
