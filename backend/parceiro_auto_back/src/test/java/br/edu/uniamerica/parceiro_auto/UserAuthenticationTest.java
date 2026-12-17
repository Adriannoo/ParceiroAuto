package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.mail.MailDeliveryException;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Fluxo completo com Spring Security e JWT reais, usando somente o banco H2 deste teste.
@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS, properties = {
        "spring.datasource.url=jdbc:h2:mem:authentication;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "integrations.brasil-api.url=http://127.0.0.1:1"
})
@AutoConfigureMockMvc
class UserAuthenticationTest {
    private static final String FRONT_ORIGIN = "http://localhost:4200";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @MockitoBean VerificationMailer mailer;

    @Test
    void registersConfirmsEmailWithCodeAndThenLogsInWithJwt() throws Exception {
        // Sem token: 401 no formato da API.
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").exists());
        mvc.perform(get("/api/companies")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer token-falso"))
                .andExpect(status().isUnauthorized());

        // Cadastro nao devolve token: a conta espera o codigo enviado por e-mail.
        String body = """
                {"login":"aluno@example.com","password":" Senha de teste 1 ","name":"Aluno"}
                """;
        var registration = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dados.login").value("aluno@example.com"))
                .andExpect(jsonPath("$.dados.token").doesNotExist()).andReturn();
        assertThat(users.findByLogin("aluno@example.com").getPassword()).isNotEqualTo(" Senha de teste 1 ");
        assertThat(users.findByLogin("aluno@example.com").isEmailVerified()).isFalse();
        // O servidor nao cria sessao (STATELESS).
        assertThat(registration.getRequest().getSession(false)).isNull();
        String code = lastCodeSentTo("aluno@example.com");

        // Senha certa, e-mail pendente: 403 com o motivo, sem token.
        mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.dados").value("EMAIL_NAO_CONFIRMADO"))
                .andExpect(jsonPath("$.mensagem").exists());

        // Codigo errado nao entra; o certo confirma e ja devolve o token.
        mvc.perform(post("/api/users/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content(codeJson("aluno@example.com", code.equals("000000") ? "111111" : "000000")))
                .andExpect(status().isBadRequest());
        var confirmed = mvc.perform(post("/api/users/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content(codeJson("aluno@example.com", code)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.user.name").value("Aluno"))
                .andExpect(jsonPath("$.dados.user.password").doesNotExist()).andReturn();
        String confirmedToken = token(confirmed);
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + confirmedToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.login").value("aluno@example.com"));
        mvc.perform(get("/api/companies").header("Authorization", "Bearer " + confirmedToken))
                .andExpect(status().isOk());

        // O codigo vale uma vez so.
        mvc.perform(post("/api/users/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content(codeJson("aluno@example.com", code)))
                .andExpect(status().isBadRequest());

        // Cadastro repetido e senha errada.
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"aluno@example.com\",\"password\":\"errada\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Login ou senha invalidos!"));

        // Login devolve um token valido.
        var login = mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token(login)))
                .andExpect(status().isOk());
    }

    @Test
    void failedMailKeepsTheAccountPendingAndDoesNotBreakTheRegistration() throws Exception {
        doThrow(new MailDeliveryException()).when(mailer).sendCode(eq("sem-envio@example.com"), any(), anyInt());

        // O e-mail sai depois da resposta: o cadastro responde 201 mesmo com o SMTP fora.
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"sem-envio@example.com\",\"password\":\"Senha@123\",\"name\":\"X\"}"))
                .andExpect(status().isCreated());
        verify(mailer, timeout(5000)).sendCode(eq("sem-envio@example.com"), any(), anyInt());
        assertThat(users.findByLogin("sem-envio@example.com").isEmailVerified()).isFalse();
    }

    @Test
    void emailIsCaseInsensitiveFromRegistrationToLogin() throws Exception {
        register("Maiuscula@Example.com", "Maiuscula");

        // Gravado em minusculas; entra digitando de qualquer jeito.
        assertThat(users.findByLogin("maiuscula@example.com")).isNotNull();
        mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\" MAIUSCULA@example.COM \",\"password\":\"Senha@123\"}"))
                .andExpect(status().isOk());
        // E nao da para abrir outra conta so trocando maiusculas.
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"MAIUSCULA@EXAMPLE.COM\",\"password\":\"Senha@123\",\"name\":\"X\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void onlyTheOwnerDeletesTheCompanyAndASecondDeleteIs404() throws Exception {
        String ownerToken = token(register("dono-exclusao@example.com", "Dono"));
        String otherToken = token(register("intrusa@example.com", "Intrusa"));
        String companyJson = """
                {"cnpj":"11444777000161","legalName":"Padaria Exclusao Ltda","tradeName":"Padaria Exclusao",
                "legalNature":"LTDA","taxRegime":"SIMPLES_NACIONAL","size":"ME","postalCode":"85801-000",
                "street":"Rua Parana","streetNumber":"10","neighborhood":"Centro","city":"Cascavel",
                "state":"PR","phone":"(45) 3030-4321","email":"padaria@example.com","active":true}
                """;
        var created = mvc.perform(post("/api/companies").header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(companyJson))
                .andExpect(status().isCreated()).andReturn();
        Number id = JsonPath.read(created.getResponse().getContentAsString(), "$.dados.id");

        // Outra conta nao exclui, e a empresa continua de pe.
        mvc.perform(delete("/api/companies/{id}", id).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/companies/{id}", id).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/companies/{id}", id).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/companies/{id}", id).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    // Toda rota da API, fora cadastro e login, exige token.
    @ParameterizedTest
    @ValueSource(strings = {"/api/companies", "/api/bank-accounts/company/1", "/api/transactions",
            "/api/transaction-categories/company/1", "/api/recurrence-rules/company/1", "/api/users/1"})
    void protectedRoutesRequireToken(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Sessao expirada ou token invalido. Entre novamente."));
    }

    @Test
    void appliesCorsThroughSpringSecurityIncludingErrors() throws Exception {
        // Preflight sem token precisa passar e liberar o header Authorization.
        mvc.perform(options("/api/users/me").header("Origin", FRONT_ORIGIN)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONT_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsStringIgnoringCase("authorization")));

        // O 401 tambem leva o header de CORS; sem isso o navegador esconde o erro do front.
        mvc.perform(get("/api/users/me").header("Origin", FRONT_ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONT_ORIGIN));

        // Origem nao liberada no preflight e recusada.
        mvc.perform(options("/api/users/me").header("Origin", "https://outro-site.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void usersOnlyAccessCompaniesTheyCreated() throws Exception {
        String ownerToken = token(register("owner@example.com", "Dono"));

        String companyJson = """
                {"cnpj":"11222333000181","legalName":"Oficina Proprietaria Ltda","tradeName":"Oficina Proprietaria",
                "legalNature":"LTDA","taxRegime":"SIMPLES_NACIONAL","size":"ME","postalCode":"85801-000",
                "street":"Avenida Brasil","streetNumber":"123","neighborhood":"Centro","city":"Cascavel",
                "state":"PR","phone":"(45) 3030-1234","email":"oficina@example.com","active":true}
                """;
        // POST com token funciona: o CSRF esta desligado.
        var companyResponse = mvc.perform(post("/api/companies").header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(companyJson))
                .andExpect(status().isCreated()).andReturn();
        Number companyIdValue = JsonPath.read(companyResponse.getResponse().getContentAsString(), "$.dados.id");
        long companyId = companyIdValue.longValue();

        mvc.perform(get("/api/companies").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.length()").value(1));
        mvc.perform(get("/api/companies/{id}", companyId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        String otherToken = token(register("other@example.com", "Outra pessoa"));

        // Outro usuario nao ve a empresa na lista e recebe 403 ao tentar abrir.
        mvc.perform(get("/api/companies").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados").isEmpty());
        mvc.perform(get("/api/companies/{id}", companyId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("Voce nao tem permissao para acessar esta empresa"));
        mvc.perform(get("/api/transaction-categories/company/{id}", companyId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        // Empresa que nao existe continua 404.
        mvc.perform(get("/api/companies/{id}", 999_999).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
    }

    // Cadastra e confirma o e-mail com o codigo que o mailer recebeu; devolve a resposta com o token.
    private MvcResult register(String login, String name) throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"%s\",\"password\":\"Senha@123\",\"name\":\"%s\"}".formatted(login, name)))
                .andExpect(status().isCreated());
        return mvc.perform(post("/api/users/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content(codeJson(login, lastCodeSentTo(login))))
                .andExpect(status().isOk()).andReturn();
    }

    private String lastCodeSentTo(String login) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        // O envio e assincrono (depois do commit): espera ate a chamada chegar.
        verify(mailer, timeout(5000).atLeastOnce()).sendCode(eq(login.toLowerCase()), code.capture(), anyInt());
        return code.getValue();
    }

    private static String codeJson(String login, String code) {
        return "{\"login\":\"%s\",\"code\":\"%s\"}".formatted(login, code);
    }

    private static String token(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.dados.token");
    }
}
