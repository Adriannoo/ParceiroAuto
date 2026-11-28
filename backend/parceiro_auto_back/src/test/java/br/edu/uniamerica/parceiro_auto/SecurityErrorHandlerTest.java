package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.security.SecurityErrorHandler;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityErrorHandlerTest {
    private final SecurityErrorHandler handler = new SecurityErrorHandler();

    @Test
    void writes401InApiFormat() throws Exception {
        // Arrange
        var response = new MockHttpServletResponse();

        // Act
        handler.commence(new MockHttpServletRequest(), response, new InsufficientAuthenticationException("sem token"));

        // Assert
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).contains("\"mensagem\":").endsWith("\"dados\":null}");
    }

    @Test
    void writes403InApiFormat() throws Exception {
        // Arrange
        var response = new MockHttpServletResponse();

        // Act
        handler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("negado"));

        // Assert
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString())
                .isEqualTo("{\"mensagem\":\"Voce nao tem permissao para acessar este recurso\",\"dados\":null}");
    }
}
