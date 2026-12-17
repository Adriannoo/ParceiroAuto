package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.UserCompany;
import br.edu.uniamerica.parceiro_auto.entity.enums.LegalNature;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.repository.CompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Base dos testes de conta e membros: contexto real (Security + JWT + H2) e ajudantes de dados.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:accountflow;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "integrations.brasil-api.url=http://127.0.0.1:1"
})
@AutoConfigureMockMvc
abstract class AccountTestSupport {

    static final String PASSWORD = "Senha@123";
    static final String NEW_PASSWORD = "Nova@4567";

    @Autowired protected MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired CompanyRepository companies;
    @Autowired UserCompanyRepository memberships;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwt;
    @MockitoBean VerificationMailer mailer;

    // ---- ajudantes ----

    User user(boolean verified) {
        return users.saveAndFlush(newUser("pessoa-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com", verified));
    }

    User newUser(String login, boolean verified) {
        User user = new User();
        user.setLogin(login);
        user.setName("Pessoa");
        user.setPassword(encoder.encode(PASSWORD));
        user.setEmailVerified(verified);
        return user;
    }

    Company company(String name, User owner, UserCompanyRole role) {
        Company company = new Company();
        company.setCnpj("%014d".formatted(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 99_999_999_999_999L)));
        company.setLegalName(name + " Ltda");
        company.setTradeName(name);
        company.setLegalNature(LegalNature.LTDA);
        company.setSize(br.edu.uniamerica.parceiro_auto.entity.enums.CompanySize.ME);
        company.setTaxRegime(br.edu.uniamerica.parceiro_auto.entity.enums.TaxRegime.SIMPLES_NACIONAL);
        company.setPostalCode("85801000");
        company.setStreet("Avenida Brasil");
        company.setStreetNumber("100");
        company.setNeighborhood("Centro");
        company.setCity("Cascavel");
        company.setState("PR");
        company.setPhone("4530301234");
        company.setEmail("contato@example.com");
        company = companies.saveAndFlush(company);
        link(company, owner, role);
        return company;
    }

    void link(Company company, User user, UserCompanyRole role) {
        UserCompany membership = new UserCompany();
        membership.setCompany(company);
        membership.setUser(user);
        membership.setRole(role);
        memberships.saveAndFlush(membership);
    }

    ResultActions postJson(String url, String body, String token) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request);
    }

    ResultActions login(String login, String password) throws Exception {
        return postJson("/api/users/login", "{\"login\":\"%s\",\"password\":\"%s\"}".formatted(login, password), null);
    }

    static String bearer(MvcResult result) throws Exception {
        return "Bearer " + JsonPath.read(result.getResponse().getContentAsString(), "$.dados.token");
    }

    static String resetJson(String login, String code, String password) {
        return "{\"login\":\"%s\",\"code\":\"%s\",\"newPassword\":\"%s\"}".formatted(login, code, password);
    }

    static String codeJson(String login, String code) {
        return "{\"login\":\"%s\",\"code\":\"%s\"}".formatted(login, code);
    }

    static String passwordJson(String current, String next) {
        return "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next);
    }

    static String emailJson(String current, String email) {
        return "{\"currentPassword\":\"%s\",\"newEmail\":\"%s\"}".formatted(current, email);
    }
}
