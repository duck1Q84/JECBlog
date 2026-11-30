package jp.ac.jec.jecblog.exception;
public class AdminArticleException extends RuntimeException {
 public AdminArticleException() { super("Article was deleted by an administrator"); }
}
