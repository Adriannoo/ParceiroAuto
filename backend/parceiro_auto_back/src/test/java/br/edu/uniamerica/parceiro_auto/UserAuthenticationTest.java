package br.edu.uniamerica.parceiro_auto;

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

    @Test
    void registersAndLogsInWithJwtAndBlocksRequestsWithoutValidToken() throws Exception {
        // Sem token: 401 no formato da API.
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").exists());
        mvc.perform(get("/api/companies")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer token-falso"))
                .andExpect(status().isUnauthorized());

        // Cadastro devolve o token: o usuario ja entra logado.
        String body = """
                {"login":"aluno@example.com","password":" Senha de teste 1 ","name":"Aluno"}
                """;
        var registration = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dados.user.name").value("Aluno"))
                .andExpect(jsonPath("$.dados.user.password").doesNotExist()).andReturn();
        assertThat(users.findByLogin("aluno@example.com").getPassword()).isNotEqualTo(" Senha de teste 1 ");
        String registrationToken = token(registration);
        // O servidor nao cria sessao (STATELESS).
        assertThat(registration.getRequest().getSession(false)).isNull();

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + registrationToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.login").value("aluno@example.com"));
        mvc.perform(get("/api/companies").header("Authorization", "Bearer " + registrationToken))
                .andExpect(status().isOk());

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

    private MvcResult register(String login, String name) throws Exception {
        return mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"%s\",\"password\":\"Senha@123\",\"name\":\"%s\"}".formatted(login, name)))
                .andExpect(status().isCreated()).andReturn();
    }

    private static String token(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.dados.token");
    }
}
