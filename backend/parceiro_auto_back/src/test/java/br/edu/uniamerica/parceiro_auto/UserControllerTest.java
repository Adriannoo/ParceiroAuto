package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.UserController;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import br.edu.uniamerica.parceiro_auto.security.SecurityConfig;
import br.edu.uniamerica.parceiro_auto.security.SecurityErrorHandler;
import br.edu.uniamerica.parceiro_auto.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

    @BeforeEach
    void setUp() {
        when(jwtService.extractUserId(TOKEN)).thenReturn(Optional.of(1L));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-gerado");
    }

    @Test
    void findsUserByIdWithoutExposingPassword() throws Exception {
        // Arrange
        when(service.findById(1L)).thenReturn(Optional.of(user()));

        // Act
        var result = mvc.perform(get("/api/users/1").header("Authorization", "Bearer " + TOKEN));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.dados.id").value(1))
                .andExpect(jsonPath("$.dados.password").doesNotExist());
    }

    @Test
    void returns404WhenUserIdDoesNotExist() throws Exception {
        // Arrange
        when(service.findById(1L)).thenReturn(Optional.empty());

        // Act
        var result = mvc.perform(get("/api/users/1").header("Authorization", "Bearer " + TOKEN));

        // Assert
        result.andExpect(status().isNotFound());
    }

    @Test
    void findsUserByLogin() throws Exception {
        // Arrange
        when(service.findByLogin("aluno")).thenReturn(user());

        // Act
        var result = mvc.perform(get("/api/users").param("login", "aluno").header("Authorization", "Bearer " + TOKEN));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.dados.login").value("aluno"));
        verify(service).findByLogin("aluno");
    }

    @Test
    void returns404WhenLoginDoesNotExist() throws Exception {
        // Act
        var result = mvc.perform(get("/api/users").param("login", "ausente").header("Authorization", "Bearer " + TOKEN));

        // Assert
        result.andExpect(status().isNotFound());
        verify(service).findByLogin("ausente");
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
        when(service.createUser("aluno", "senha123", "Aluno")).thenReturn(user());

        // Act
        var result = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"aluno\",\"password\":\"senha123\",\"name\":\"Aluno\"}"));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.dados.token").value("jwt-gerado"))
                .andExpect(jsonPath("$.dados.user.name").value("Aluno"));
        verify(service).createUser("aluno", "senha123", "Aluno");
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
