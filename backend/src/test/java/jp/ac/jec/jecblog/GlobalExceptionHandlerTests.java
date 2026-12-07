package jp.ac.jec.jecblog;

import jp.ac.jec.jecblog.controller.AuthController;
import jp.ac.jec.jecblog.exception.GlobalExceptionHandler;
import jp.ac.jec.jecblog.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTests {
    @Test
    void internalErrorsReturnGenericResponseWithoutSensitiveDetails() throws Exception {
        UserService service = mock(UserService.class);
        when(service.register(any())).thenThrow(new RuntimeException("database password and SQL details"));
        var mvc = MockMvcBuilders.standaloneSetup(new AuthController(service, mock(jp.ac.jec.jecblog.service.AuthService.class),
                        mock(jp.ac.jec.jecblog.service.PasswordResetService.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"test@example.com\",\"password\":\"TestPass123!\",\"displayName\":\"Student\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"code\":\"INTERNAL_ERROR\",\"message\":\"An unexpected error occurred\",\"fieldErrors\":{}}"));
    }
}
