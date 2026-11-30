package jp.ac.jec.jecblog.exception;
public class AdminUserException extends RuntimeException {
    private final int status;
    private final String code;
    public AdminUserException(int status, String code) { super(code); this.status=status; this.code=code; }
    public int getStatus() { return status; }
    public String getCode() { return code; }
}
