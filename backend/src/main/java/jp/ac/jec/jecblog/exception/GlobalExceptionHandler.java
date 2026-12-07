package jp.ac.jec.jecblog.exception;

import java.util.LinkedHashMap;
import jp.ac.jec.jecblog.dto.ApiError;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(AdminArticleException.class)
    public ResponseEntity<ApiError> adminArticleDeleted(AdminArticleException e) {
        return ResponseEntity.status(409).body(ApiError.of("ARTICLE_ADMIN_DELETED", "Article was deleted by an administrator"));
    }

    @ExceptionHandler(AdminUserException.class)
    public ResponseEntity<ApiError> adminUser(AdminUserException e) {
        return ResponseEntity.status(e.getStatus()).body(ApiError.of(e.getCode(), "User management request rejected"));
    }
    @ExceptionHandler(org.springframework.dao.PessimisticLockingFailureException.class)
    public ResponseEntity<ApiError> lockConflict(Exception e) {
        return ResponseEntity.status(409).body(ApiError.of("UPDATE_CONFLICT", "Retry the operation"));
    }

    @ExceptionHandler(CommentNotFoundException.class)
    public ResponseEntity<ApiError> commentNotFound(CommentNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of("COMMENT_NOT_FOUND", "Comment not found"));
    }

    @ExceptionHandler(ClassificationConflictException.class)
    public ResponseEntity<ApiError> classificationConflict(ClassificationConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of(exception.getCode(), exception.getMessage()));
    }

    @ExceptionHandler(ClassificationNotFoundException.class)
    public ResponseEntity<ApiError> classificationNotFound(ClassificationNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(exception.getCode(), exception.getMessage()));
    }
    @ExceptionHandler(PasswordResetException.class)
    public ResponseEntity<ApiError> passwordReset(PasswordResetException exception) {
        return ResponseEntity.badRequest().body(ApiError.of("RESET_TOKEN_INVALID", exception.getMessage()));
    }

    @ExceptionHandler(ImageException.class)
    public ResponseEntity<ApiError> image(ImageException exception) {
        return ResponseEntity.status(exception.getStatus()).body(ApiError.of(exception.getCode(), exception.getMessage()));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> uploadTooLarge(Exception exception) {
        var error = jp.ac.jec.jecblog.service.ImageService.tooLarge();
        return ResponseEntity.status(error.getStatus()).body(ApiError.of(error.getCode(), error.getMessage()));
    }

    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    public ResponseEntity<ApiError> invalidUpload(Exception exception) {
        return ResponseEntity.badRequest().body(ApiError.of("INVALID_REQUEST", "Invalid request body"));
    }

    @ExceptionHandler(ArticleNotFoundException.class)
    public ResponseEntity<ApiError> articleNotFound(ArticleNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of("ARTICLE_NOT_FOUND", "Article not found"));
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiError> accessDenied(org.springframework.security.access.AccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiError.of("FORBIDDEN", "Access denied"));
    }

    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    public ResponseEntity<ApiError> authenticationRequired(org.springframework.security.core.AuthenticationException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of("UNAUTHORIZED", "Authentication required"));
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> invalidArgument(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(ApiError.of("INVALID_REQUEST", "Invalid request parameter"));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> invalidCredentials(InvalidCredentialsException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of("INVALID_CREDENTIALS", "Invalid email or password"));
    }
    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ApiError> duplicateEmail(DuplicateEmailException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of("EMAIL_ALREADY_EXISTS", "Email is already registered"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validation(MethodArgumentNotValidException exception) {
        var errors = new LinkedHashMap<String, String>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR", "Invalid request fields", errors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> malformedJson(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiError.of("INVALID_REQUEST", "Invalid JSON request"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception exception) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(error.getStatusCode())
                    .body(ApiError.of("REQUEST_ERROR", "Request could not be processed"));
        }
        // Never return database messages, stack traces or request values to clients.
        return ResponseEntity.internalServerError()
                .body(ApiError.of("INTERNAL_ERROR", "An unexpected error occurred"));
    }
}
