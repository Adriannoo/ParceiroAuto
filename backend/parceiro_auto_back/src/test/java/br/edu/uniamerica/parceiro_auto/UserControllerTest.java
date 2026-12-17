package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.UserController;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import br.edu.uniamerica.parceiro_auto.security.SecurityConfig;
import br.edu.uniamerica.parceiro_auto.security.SecurityErrorHandler;
import br.edu.uniamerica.parceiro_auto.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.ParameterizedTest;
import br.edu.uniamerica.parceiro_auto.service.EmailDomainChecker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Usa as regras reais do Spring Security; so o JwtService e simulado.
@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, SecurityErrorHandler.class})
class UserControllerTest {
    private static final String TOKEN = "token-valido";

    @Autowired private MockMvc mvc;
    @MockitoBean private UserService service;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private EmailDomainChecker emailDomainChecker;

    @BeforeEach
    void setUp() {
        when(jwtService.extractUserId(TOKEN)).thenReturn(Optional.of(1L));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-gerado");
    }

    @Test
    void doesNotExposeUserLookupRoutes() throws Exception {
        // Consultas de outros usuarios foram removidas: so o /me devolve dados de usuario.
        mvc.perform(get("/api/users/1").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/users").param("login", "aluno").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void returnsUserOfTheToken() throws Exception {
        // Arrange
        when(service.findById(1L)).thenReturn(Optional.of(user()));

        // Act
        var result = mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + TOKEN));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.dados.login").value("aluno"));
    }

    @Test
    void returns401WhenTokenUserNoLongerExists() throws Exception {
        // Arrange
        when(service.findById(1L)).thenReturn(Optional.empty());

        // Act
        var result = mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + TOKEN));

        // Assert
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Sessao expirada. Entre novamente."));
    }

    @Test
    void rejectsRequestWithoutTokenWith401Json() throws Exception {
        // Act
        var result = mvc.perform(get("/api/users/me"));

        // Assert
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").exists())
                .andExpect(jsonPath("$.dados").doesNotExist());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidTokenWith401() throws Exception {
        // Arrange
        when(jwtService.extractUserId("token-falso")).thenReturn(Optional.empty());

        // Act
        var result = mvc.perform(get("/api/users/me").header("Authorization", "Bearer token-falso"));

        // Assert
        result.andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void ignoresAuthorizationHeaderThatIsNotBearer() throws Exception {
        // Act
        var result = mvc.perform(get("/api/users/me").header("Authorization", "Basic YWx1bm86c2VuaGE="));

        // Assert
        result.andExpect(status().isUnauthorized());
        verify(jwtService, never()).extractUserId(any());
    }

    @Test
    void authenticatesAndReturnsToken() throws Exception {
        // Arrange
        when(service.authenticate("aluno", "senha123")).thenReturn(user());

        // Act
        var result = mvc.perform(post("/api/users/login")
                .contentType(MediaType.APPLICATION_JSON).content("{\"login\":\"aluno\",\"password\":\"senha123\"}"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.token").value("jwt-gerado"))
                .andExpect(jsonPath("$.dados.user.id").value(1))
                .andExpect(jsonPath("$.dados.user.password").doesNotExist());
    }

    @Test
    void rejectsInvalidCredentialsWithoutToken() throws Exception {
        // Act
        var result = mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"aluno\",\"password\":\"senha123\"}"));

        // Assert
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Login ou senha invalidos!"))
                .andExpect(jsonPath("$.dados").doesNotExist());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void createsUserAndReturnsToken() throws Exception {
        // Arrange
        when(service.createUser("aluno@empresa.com.br", "Senha@123", "Aluno")).thenReturn(user());

        // Act
        var result = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"aluno@empresa.com.br\",\"password\":\"Senha@123\",\"name\":\"Aluno\"}"));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.dados.token").value("jwt-gerado"))
                .andExpect(jsonPath("$.dados.user.name").value("Aluno"));
        verify(emailDomainChecker).requireReceivesMail("aluno@empresa.com.br");
        verify(service).createUser("aluno@empresa.com.br", "Senha@123", "Aluno");
    }

    @ParameterizedTest
    @CsvSource({
            "aluno, Senha@123, login",
            "aluno@empresa, Senha@123, login",
            "aluno@empresa.com.br, senha123, password",
            "aluno@empresa.com.br, Senha1234, password",
            "aluno@empresa.com.br, Se@1, password"
    })
    void rejectsWeakPasswordOrMalformedEmail(String login, String password, String field) throws Exception {
        // Act
        var result = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"%s\",\"password\":\"%s\",\"name\":\"Aluno\"}".formatted(login, password)));

        // Assert
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.dados." + field).exists());
        verifyNoInteractions(service, emailDomainChecker);
    }

    @Test
    void rejectsDomainThatDoesNotReceiveMail() throws Exception {
        // Arrange
        doThrow(new IllegalArgumentException("O domínio asdasd.com não recebe e-mails. Confira o endereço."))
                .when(emailDomainChecker).requireReceivesMail("fulano@asdasd.com");

        // Act
        var result = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"fulano@asdasd.com\",\"password\":\"Senha@123\",\"name\":\"Fulano\"}"));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("O domínio asdasd.com não recebe e-mails. Confira o endereço."));
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidRegistrationWithoutCallingService() throws Exception {
        // Act
        var result = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("{}"));

        // Assert
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.dados.login").exists());
        verifyNoInteractions(service);
    }

    private static User user() {
        User user = new User();
        user.setId(1L);
        user.setLogin("aluno");
        user.setName("Aluno");
        user.setPassword("hash-que-nao-deve-aparecer");
        return user;
    }
}
