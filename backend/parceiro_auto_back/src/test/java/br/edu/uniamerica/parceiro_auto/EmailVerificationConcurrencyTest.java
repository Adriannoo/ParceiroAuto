package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.exception.InvalidVerificationCodeException;
import br.edu.uniamerica.parceiro_auto.service.EmailVerificationService;
import br.edu.uniamerica.parceiro_auto.service.RegistrationService;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

// Codigo de confirmacao sob pedidos simultaneos, no Postgres real (lock de linha e noRollbackFor de verdade).
// Executa somente quando um banco separado de teste for informado: -Dtest.postgres.url=...
@EnabledIfSystemProperty(named = "test.postgres.url", matches = ".+")
@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "integrations.brasil-api.url=http://127.0.0.1:1"})
class EmailVerificationConcurrencyTest {
    private static final String SCHEMA = "test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String LOGIN_PREFIX = "concorrencia-";

    @Autowired RegistrationService registration;
    @Autowired EmailVerificationService verification;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean VerificationMailer mailer;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("test.postgres.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("test.postgres.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("test.postgres.password",
                System.getenv().getOrDefault("TEST_POSTGRES_PASSWORD", "")));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.datasource.hikari.schema", () -> SCHEMA);
        registry.add("spring.flyway.schemas", () -> SCHEMA);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterEach
    void removesTheAccountsOfTheseTests() {
        // email_verification sai junto (ON DELETE CASCADE da V7).
        jdbc.update("DELETE FROM app_user WHERE login LIKE ?", LOGIN_PREFIX + "%");
    }

    @Test
    void wrongCodesInParallelNeverPassTheAttemptLimit() throws Exception {
        String login = newAccount();
        String code = codeSentTo(login);
        String wrong = code.equals("000000") ? "111111" : "000000";

        List<Object> results = runTogether(8, () -> verification.confirm(login, wrong));

        assertThat(results).allMatch(InvalidVerificationCodeException.class::isInstance);
        // Cada tentativa errada foi gravada, uma de cada vez, ate o teto; nenhuma passou disso.
        assertThat(attemptsOf(login)).isEqualTo(5);
        assertThatThrownBy(() -> verification.confirm(login, code))
                .hasMessage("Muitas tentativas com este código. Peça um novo código.");
        assertThat(isVerified(login)).isFalse();
    }

    @Test
    void twoConfirmationsWithTheRightCodeAtTheSameTimeSucceedOnce() throws Exception {
        String login = newAccount();
        String code = codeSentTo(login);

        List<Object> results = runTogether(2, () -> verification.confirm(login, code));

        assertThat(results).filteredOn(r -> !(r instanceof Throwable)).hasSize(1);
        assertThat(results).filteredOn(InvalidVerificationCodeException.class::isInstance).hasSize(1);
        assertThat(isVerified(login)).isTrue();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM email_verification v JOIN app_user u ON u.id = v.fk_id_user WHERE u.login = ?
                """, Integer.class, login)).isZero();
    }

    private String newAccount() {
        // Curto: o login tem no maximo 50 caracteres.
        String login = LOGIN_PREFIX + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        registration.register(login, "Senha@123", "Teste");
        return login;
    }

    private String codeSentTo(String login) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailer, timeout(5000)).sendCode(eq(login), code.capture(), anyInt());
        return code.getValue();
    }

    private int attemptsOf(String login) {
        return jdbc.queryForObject("""
                SELECT v.attempts FROM email_verification v JOIN app_user u ON u.id = v.fk_id_user WHERE u.login = ?
                """, Integer.class, login);
    }

    private boolean isVerified(String login) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT email_verified FROM app_user WHERE login = ?",
                Boolean.class, login));
    }

    // Dispara as chamadas ao mesmo tempo (barreira) e devolve o resultado ou a excecao de cada uma.
    private static List<Object> runTogether(int calls, Callable<?> action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (int i = 0; i < calls; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        return action.call();
                    } catch (Exception ex) {
                        return ex;
                    }
                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
