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

// Conta pela rota real (Spring Security + JWT + banco H2): senha nova por codigo, entrar com codigo,
// troca de senha que derruba os outros aparelhos, troca de e-mail, nome e exclusao da conta.
class AccountFlowIntegrationTest extends AccountTestSupport {

    @Test
    void forgotPasswordWithCodeCreatesNewPasswordAndLogsOutOtherDevices() throws Exception {
        User ana = user(true);
        String oldToken = jwt.generateToken(ana);

        postJson("/api/users/password-reset", "{\"login\":\"%s\"}".formatted(ana.getLogin().toUpperCase()), null)
                .andExpect(status().isAccepted());
        String code = MailCodes.lastCode(mailer, ana.getLogin());

        var result = postJson("/api/users/password-reset/confirm", resetJson(ana.getLogin(), code, NEW_PASSWORD), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.user.login").value(ana.getLogin()))
                .andReturn();

        // O token antigo (outro aparelho) deixou de valer; o novo entra.
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", bearer(result))).andExpect(status().isOk());
        login(ana.getLogin(), NEW_PASSWORD).andExpect(status().isOk());
        login(ana.getLogin(), PASSWORD).andExpect(status().isUnauthorized());
        verify(mailer, timeout(5000)).send(eq(ana.getLogin()), contains("senha do Parceiro Auto foi trocada"), any());

        // O codigo e de uso unico.
        postJson("/api/users/password-reset/confirm", resetJson(ana.getLogin(), code, "Outra@9999"), null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void forgotPasswordAnswersTheSameForUnknownOrUnconfirmedAccountsAndSendsNothing() throws Exception {
        User pending = user(false);

        postJson("/api/users/password-reset", "{\"login\":\"ninguem@example.com\"}", null).andExpect(status().isAccepted());
        postJson("/api/users/password-reset", "{\"login\":\"%s\"}".formatted(pending.getLogin()), null).andExpect(status().isAccepted());
        postJson("/api/users/password-reset/confirm", resetJson("ninguem@example.com", "123456", NEW_PASSWORD), null)
                .andExpect(status().isBadRequest());

        verify(mailer, never()).send(eq("ninguem@example.com"), any(), any());
        verify(mailer, never()).send(eq(pending.getLogin()), any(), any());
    }

    @Test
    void weakNewPasswordAndWrongCodeAreRefused() throws Exception {
        User ana = user(true);
        postJson("/api/users/password-reset", "{\"login\":\"%s\"}".formatted(ana.getLogin()), null);
        String code = MailCodes.lastCode(mailer, ana.getLogin());

        postJson("/api/users/password-reset/confirm", resetJson(ana.getLogin(), code, "fraca"), null)
                .andExpect(status().isBadRequest());
        String wrong = code.equals("000000") ? "111111" : "000000";
        postJson("/api/users/password-reset/confirm", resetJson(ana.getLogin(), wrong, NEW_PASSWORD), null)
                .andExpect(status().isBadRequest());
        // A tentativa errada nao gastou o codigo certo.
        postJson("/api/users/password-reset/confirm", resetJson(ana.getLogin(), code, NEW_PASSWORD), null)
                .andExpect(status().isOk());
    }

    @Test
    void loginWithCodeOnlyWorksOnceAndOnlyForConfirmedAccounts() throws Exception {
        User ana = user(true);
        postJson("/api/users/login-code", "{\"login\":\"%s\"}".formatted(ana.getLogin()), null).andExpect(status().isAccepted());
        String code = MailCodes.lastCode(mailer, ana.getLogin());

        var result = postJson("/api/users/login-code/confirm", codeJson(ana.getLogin(), code), null)
                .andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/users/me").header("Authorization", bearer(result))).andExpect(status().isOk());
        postJson("/api/users/login-code/confirm", codeJson(ana.getLogin(), code), null).andExpect(status().isBadRequest());
        postJson("/api/users/login-code/confirm", codeJson("ninguem@example.com", code), null).andExpect(status().isBadRequest());
        assertThat(users.findById(ana.getId()).orElseThrow().getLastLoginAt()).isNotNull();
    }

    @Test
    void changePasswordNeedsTheCurrentOneAndReturnsATokenThatStillWorks() throws Exception {
        User ana = user(true);
        String token = jwt.generateToken(ana);

        postJson("/api/users/me/password", passwordJson("Errada@123", NEW_PASSWORD), token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Senha atual incorreta."));
        var result = postJson("/api/users/me/password", passwordJson(PASSWORD, NEW_PASSWORD), token)
                .andExpect(status().isOk()).andReturn();

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me/account").header("Authorization", bearer(result)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.passwordChangedAt").isNotEmpty());
    }

    @Test
    void logoutEverywhereKeepsOnlyTheNewToken() throws Exception {
        User ana = user(true);
        String phone = jwt.generateToken(ana);
        String laptop = jwt.generateToken(ana);

        var result = postJson("/api/users/me/logout-all", "", laptop).andExpect(status().isOk()).andReturn();

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + phone)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + laptop)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", bearer(result))).andExpect(status().isOk());
    }

    @Test
    void renameAndAccountData() throws Exception {
        User ana = user(true);
        String token = jwt.generateToken(ana);

        mvc.perform(patch("/api/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  Ana Paula  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.name").value("Ana Paula"))
                .andExpect(jsonPath("$.dados.login").value(ana.getLogin()));
        mvc.perform(patch("/api/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changeEmailSendsCodeToTheNewAddressAndWarnsTheOldOne() throws Exception {
        User ana = user(true);
        User other = user(true);
        String token = jwt.generateToken(ana);
        String newEmail = "nova-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";

        postJson("/api/users/me/email", emailJson("Errada@123", newEmail), token).andExpect(status().isBadRequest());
        postJson("/api/users/me/email", emailJson(PASSWORD, ana.getLogin()), token).andExpect(status().isBadRequest());
        postJson("/api/users/me/email", emailJson(PASSWORD, other.getLogin()), token).andExpect(status().isConflict());
        postJson("/api/users/me/email", emailJson(PASSWORD, newEmail.toUpperCase()), token).andExpect(status().isAccepted());
        String code = MailCodes.lastCode(mailer, newEmail);

        postJson("/api/users/me/email/confirm", "{\"code\":\"%s\"}".formatted(code), token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.user.login").value(newEmail));
        verify(mailer, timeout(5000)).send(eq(ana.getLogin()), contains("e-mail da sua conta"), any());
        login(newEmail, PASSWORD).andExpect(status().isOk());
        login(ana.getLogin(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void emailTakenBetweenRequestAndConfirmIsRefused() throws Exception {
        User ana = user(true);
        String token = jwt.generateToken(ana);
        String newEmail = "disputa-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        postJson("/api/users/me/email", emailJson(PASSWORD, newEmail), token).andExpect(status().isAccepted());
        String code = MailCodes.lastCode(mailer, newEmail);
        users.saveAndFlush(newUser(newEmail, true));

        postJson("/api/users/me/email/confirm", "{\"code\":\"%s\"}".formatted(code), token).andExpect(status().isConflict());
    }

    @Test
    void deleteAccountIsBlockedForSoleOwnerAndOnlyLeavesCompaniesWhereTheUserIsGuest() throws Exception {
        User owner = user(true);
        User accountant = user(true);
        Company shop = company("Padaria Sol", owner, UserCompanyRole.OWNER);
        link(shop, accountant, UserCompanyRole.MANAGER);
        String ownerToken = jwt.generateToken(owner);
        String accountantToken = jwt.generateToken(accountant);

        postJson("/api/users/me/delete", "{\"currentPassword\":\"Errada@1\"}", accountantToken).andExpect(status().isBadRequest());
        postJson("/api/users/me/delete", "{\"currentPassword\":\"%s\"}".formatted(PASSWORD), ownerToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("Padaria Sol")));

        postJson("/api/users/me/delete", "{\"currentPassword\":\"%s\"}".formatted(PASSWORD), accountantToken)
                .andExpect(status().isNoContent());
        assertThat(users.findById(accountant.getId())).isEmpty();
        assertThat(memberships.existsByCompany_IdAndUser_Id(shop.getId(), owner.getId())).isTrue();
        assertThat(companies.findById(shop.getId())).isPresent();
        // O token de quem saiu nao vale mais.
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + accountantToken)).andExpect(status().isUnauthorized());
    }

    @Test
    void ownerWithAnotherOwnerCanDeleteTheAccount() throws Exception {
        User first = user(true);
        User second = user(true);
        Company shop = company("Oficina Dois Donos", first, UserCompanyRole.OWNER);
        link(shop, second, UserCompanyRole.OWNER);

        postJson("/api/users/me/delete", "{\"currentPassword\":\"%s\"}".formatted(PASSWORD), jwt.generateToken(first))
                .andExpect(status().isNoContent());
        assertThat(memberships.findByCompanyOrderById(shop)).extracting(m -> m.getUser().getId()).containsExactly(second.getId());
    }
}
