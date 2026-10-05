package jp.ac.jec.jecblog.exception;

public class ArticleNotFoundException extends RuntimeException {
    public ArticleNotFoundException() {
        super("Article not found");
    }
}
