package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.exception.InvalidVerificationCodeException;
import br.edu.uniamerica.parceiro_auto.repository.EmailVerificationRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.EmailVerificationService;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// Regras do codigo: 6 digitos, 10 minutos, 5 tentativas e reenvio a cada 60 segundos.
class EmailVerificationServiceTest {

    private final EmailVerificationRepository verifications = mock(EmailVerificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final VerificationMailer mailer = mock(VerificationMailer.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-17T12:00:00Z"));
    private final EmailVerificationService service = new EmailVerificationService(
            verifications, users, new BCryptPasswordEncoder(4), mailer, clock);

    private User user;
    private EmailVerification stored;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(7L);
        user.setLogin("ana@empresa.com.br");
        user.setName("Ana");
        when(users.findByLogin("ana@empresa.com.br")).thenReturn(user);
        when(verifications.save(any())).thenAnswer(invocation -> {
            stored = invocation.getArgument(0);
            return stored;
        });
        when(verifications.findByUser(user)).thenAnswer(invocation -> Optional.ofNullable(stored));
        when(verifications.findForCheck(user)).thenAnswer(invocation -> Optional.ofNullable(stored));
    }

    @Test
    void sendsSixDigitCodeAndStoresOnlyItsHash() {
        service.start(user);

        String code = sentCode();
        assertThat(code).matches("\\d{6}");
        assertThat(stored.getCodeHash()).isNotEqualTo(code).hasSizeGreaterThan(20);
        assertThat(stored.getExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofMinutes(10)));
    }

    @Test
    void rightCodeConfirmsOnceAndDeletesTheCode() {
        service.start(user);

        User confirmed = service.confirm(" ana@empresa.com.br ", " " + sentCode() + " ");

        assertThat(confirmed.isEmailVerified()).isTrue();
        verify(verifications).delete(stored);
    }

    @Test
    void expiredCodeIsRefused() {
        service.start(user);
        String code = sentCode();
        clock.advance(Duration.ofMinutes(10).plusSeconds(1));

        assertThatThrownBy(() -> service.confirm("ana@empresa.com.br", code))
                .isInstanceOf(InvalidVerificationCodeException.class);
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void fiveWrongAttemptsBlockEvenTheRightCode() {
        service.start(user);
        String code = sentCode();
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.confirm("ana@empresa.com.br", wrong))
                    .isInstanceOf(InvalidVerificationCodeException.class);
        }

        assertThatThrownBy(() -> service.confirm("ana@empresa.com.br", code))
                .hasMessage("Muitas tentativas com este código. Peça um novo código.");
        assertThat(stored.getAttempts()).isEqualTo(5);
    }

    @Test
    void resendWaitsSixtySecondsAndThenIssuesANewCodeWithFreshAttempts() {
        service.start(user);
        stored.setAttempts(3);

        clock.advance(Duration.ofSeconds(59));
        service.resend("ana@empresa.com.br");
        verify(mailer, times(1)).sendCode(any(), any(), any(), anyInt());

        clock.advance(Duration.ofSeconds(1));
        service.resend("ana@empresa.com.br");
        verify(mailer, times(2)).sendCode(any(), any(), any(), anyInt());
        assertThat(stored.getAttempts()).isZero();
    }

    @Test
    void resendIsSilentForUnknownOrConfirmedAccounts() {
        service.resend("ninguem@empresa.com.br");
        user.setEmailVerified(true);
        service.resend("ana@empresa.com.br");

        verifyNoInteractions(mailer);
        verify(verifications, never()).save(any());
    }

    private String sentCode() {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailer, atLeastOnce()).sendCode(eq("ana@empresa.com.br"), eq("Ana"), code.capture(), eq(10));
        return code.getValue();
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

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
