package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Envio de codigo pela rota real com o modo SMTP de verdade (listener assincrono + SmtpVerificationMailer).
// So o servidor SMTP e simulado: ele recusa o login, como faria com usuario ou senha errados.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maildelivery;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "integrations.brasil-api.url=http://127.0.0.1:1",
        "app.mail.mode=smtp", "app.mail.from=contato@parceiroauto.com.br",
        "spring.mail.username=usuario-de-teste", "spring.mail.password=senha-de-teste"
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class MailDeliveryIntegrationTest {

    private static final String PASSWORD = "Senha@123";

    @TestConfiguration
    static class Clocks {
        @Bean
        @Primary
        MovableClock movableClock() {
            return new MovableClock();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired MovableClock clock;
    @MockitoBean JavaMailSender smtp;

    @Test
    void signupStillAnswersAndKeepsTheCodeWhenTheMailFailsAndTheResendWorksAfter60Seconds() throws Exception {
        smtpRefusesLogin();
        String login = newLogin();

        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"%s\",\"password\":\"%s\",\"name\":\"Ana\"}".formatted(login, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mensagem").value("Enviamos um código para o seu e-mail."));
        verify(smtp, timeout(5000)).send(any(SimpleMailMessage.class));
        assertThat(pendingCodes(login)).isEqualTo(1);
        assertThat(users.findByLogin(login).isEmailVerified()).isFalse();

        // Antes de 60 s o reenvio e ignorado (nenhuma tentativa nova).
        resend(login);
        verify(smtp, after(500).times(1)).send(any(SimpleMailMessage.class));

        // Depois de 60 s, com o SMTP de volta, o codigo novo chega e confirma a conta.
        clock.advance(Duration.ofSeconds(61));
        doNothing().when(smtp).send(any(SimpleMailMessage.class));
        resend(login);
        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp, timeout(5000).times(2)).send(sent.capture());
        String code = sent.getValue().getSubject().substring(0, 6);
        mvc.perform(post("/api/users/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"%s\",\"code\":\"%s\"}".formatted(login, code)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.token").isNotEmpty());
        assertThat(users.findByLogin(login).isEmailVerified()).isTrue();
    }

    @Test
    void passwordResetAnswersTheSameForAnExistingAndAnUnknownEmailEvenWhenTheMailFails() throws Exception {
        smtpRefusesLogin();
        String existing = verifiedUser();

        MvcResult forExisting = passwordReset(existing);
        verify(smtp, timeout(5000)).send(any(SimpleMailMessage.class));
        MvcResult forUnknown = passwordReset(newLogin());

        assertThat(forUnknown.getResponse().getStatus()).isEqualTo(forExisting.getResponse().getStatus()).isEqualTo(202);
        assertThat(forUnknown.getResponse().getContentAsString()).isEqualTo(forExisting.getResponse().getContentAsString());
        // So a conta que existe gerou tentativa de envio.
        verify(smtp, after(500).times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void aRefusedSmtpLoginIsLoggedOnlyByErrorTypeWithoutTheEmailOrTheCode(CapturedOutput output) throws Exception {
        smtpRefusesLogin();
        String login = verifiedUser();

        passwordReset(login);
        ArgumentCaptor<SimpleMailMessage> attempted = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp, timeout(5000)).send(attempted.capture());
        String code = attempted.getValue().getSubject().substring(0, 6);
        waitForLog(output, "E-mail nao enviado");

        assertThat(output.getAll())
                .contains("Falha ao enviar e-mail: MailAuthenticationException")
                .doesNotContain(login)
                .doesNotContain(code)
                .doesNotContain("senha-de-teste");
    }

    @Test
    void anUnknownEmailNeverReachesTheSmtpServer() throws Exception {
        passwordReset(newLogin());
        verify(smtp, after(500).never()).send(any(SimpleMailMessage.class));
    }

    // ---- ajudantes ----

    private void smtpRefusesLogin() {
        doThrow(new MailAuthenticationException("535 Authentication failed")).when(smtp).send(any(SimpleMailMessage.class));
    }

    private static String newLogin() {
        return "envio-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private String verifiedUser() {
        User user = new User();
        user.setLogin(newLogin());
        user.setName("Pessoa");
        user.setPassword(encoder.encode(PASSWORD));
        user.setEmailVerified(true);
        return users.saveAndFlush(user).getLogin();
    }

    private MvcResult passwordReset(String login) throws Exception {
        return mvc.perform(post("/api/users/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"%s\"}".formatted(login))).andReturn();
    }

    private void resend(String login) throws Exception {
        mvc.perform(post("/api/users/verify-email/resend").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"%s\"}".formatted(login)))
                .andExpect(status().isAccepted());
    }

    private int pendingCodes(String login) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM email_verification v JOIN app_user u ON u.id = v.fk_id_user WHERE u.login = ?
                """, Integer.class, login);
    }

    // O aviso sai na thread do envio, depois da chamada ao SMTP: espera ele aparecer.
    private static void waitForLog(CapturedOutput output, String text) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (!output.getAll().contains(text) && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertThat(output.getAll()).contains(text);
    }

    // Relogio que o teste adianta: o intervalo de 60 s do reenvio passa sem esperar de verdade.
    static final class MovableClock extends Clock {
        private volatile Instant now = Instant.now();

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("America/Sao_Paulo");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
