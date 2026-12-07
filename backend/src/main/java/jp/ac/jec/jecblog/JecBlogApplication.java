package jp.ac.jec.jecblog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableAsync
public class JecBlogApplication {
    public static void main(String[] args) {
        SpringApplication.run(JecBlogApplication.class, args);
    }
}
