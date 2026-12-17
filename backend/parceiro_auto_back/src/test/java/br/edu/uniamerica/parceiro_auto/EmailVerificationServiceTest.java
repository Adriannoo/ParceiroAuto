package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.exception.InvalidVerificationCodeException;
import br.edu.uniamerica.parceiro_auto.repository.EmailVerificationRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.EmailVerificationService;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationCodeIssued;
import org.springframework.context.ApplicationEventPublisher;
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

// Regras do codigo: 6 digitos, 10 minutos, 5 tentativas, reenvio a cada 60 segundos e 3 codigos por hora.
class EmailVerificationServiceTest {

    private final EmailVerificationRepository verifications = mock(EmailVerificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-17T12:00:00Z"));
    private final EmailVerificationService service = new EmailVerificationService(
            verifications, users, new BCryptPasswordEncoder(4), events, clock);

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

        // O login vem com espacos e maiusculas: a busca e sempre em minusculas.
        User confirmed = service.confirm(" ANA@Empresa.com.br ", " " + sentCode() + " ");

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
        verify(events, times(1)).publishEvent(any(VerificationCodeIssued.class));

        clock.advance(Duration.ofSeconds(1));
        service.resend("ana@empresa.com.br");
        verify(events, times(2)).publishEvent(any(VerificationCodeIssued.class));
        assertThat(stored.getAttempts()).isZero();
    }

    @Test
    void codeStillWorksAtTheExactExpiryInstant() {
        service.start(user);
        String code = sentCode();
        clock.advance(Duration.ofMinutes(10));

        assertThat(service.confirm("ana@empresa.com.br", code).isEmailVerified()).isTrue();
    }

    @Test
    void atMostThreeCodesPerHourSoResendCannotBuyUnlimitedGuesses() {
        service.start(user);
        clock.advance(Duration.ofMinutes(1));
        service.resend("ana@empresa.com.br");
        clock.advance(Duration.ofMinutes(1));
        service.resend("ana@empresa.com.br");
        verify(events, times(3)).publishEvent(any(VerificationCodeIssued.class));

        // Quarto pedido na mesma hora: ignorado, e as tentativas do codigo atual nao voltam a zero.
        stored.setAttempts(5);
        clock.advance(Duration.ofMinutes(1));
        service.resend("ana@empresa.com.br");
        verify(events, times(3)).publishEvent(any(VerificationCodeIssued.class));
        assertThat(stored.getAttempts()).isEqualTo(5);

        // Uma hora depois do primeiro envio a janela recomeca.
        clock.advance(Duration.ofMinutes(57));
        service.resend("ana@empresa.com.br");
        verify(events, times(4)).publishEvent(any(VerificationCodeIssued.class));
        assertThat(stored.getAttempts()).isZero();
        assertThat(stored.getSends()).isEqualTo(1);
    }

    @Test
    void pendingAccountCanBeTakenOverOnlyAfterTwentyFourHoursEvenWithResends() {
        service.start(user);
        clock.advance(Duration.ofHours(23));
        service.resend("ana@empresa.com.br");
        assertThat(service.isReplaceable(user)).isFalse();

        clock.advance(Duration.ofHours(1));
        assertThat(service.isReplaceable(user)).isTrue();

        // O cadastro novo recomeca tudo: prazo de 24 h, teto de envios e tentativas.
        stored.setAttempts(4);
        service.restartPending(user);
        assertThat(service.isReplaceable(user)).isFalse();
        assertThat(stored.getAttempts()).isZero();
        assertThat(stored.getSends()).isEqualTo(1);
    }

    @Test
    void confirmRefusesUnknownConfirmedOrCodelessAccountsAndCountsAMissingCode() {
        assertThatThrownBy(() -> service.confirm("ninguem@empresa.com.br", "123456"))
                .isInstanceOf(InvalidVerificationCodeException.class);
        assertThatThrownBy(() -> service.confirm(" ", "123456"))
                .isInstanceOf(InvalidVerificationCodeException.class);
        assertThatThrownBy(() -> service.confirm("ana@empresa.com.br", "123456"))
                .isInstanceOf(InvalidVerificationCodeException.class);

        service.start(user);
        assertThatThrownBy(() -> service.confirm("ana@empresa.com.br", null))
                .isInstanceOf(InvalidVerificationCodeException.class);
        assertThat(stored.getAttempts()).isEqualTo(1);

        user.setEmailVerified(true);
        assertThatThrownBy(() -> service.confirm("ana@empresa.com.br", "123456"))
                .isInstanceOf(InvalidVerificationCodeException.class);
    }

    @Test
    void accountWithoutCodeRowGetsAFreshCodeOnResendAndIsReplaceable() {
        assertThat(service.isReplaceable(user)).isTrue();

        service.resend("ana@empresa.com.br");

        assertThat(sentCode()).matches("\\d{6}");
        assertThat(stored.getSends()).isEqualTo(1);
    }

    @Test
    void resendIsSilentForUnknownOrConfirmedAccounts() {
        service.resend("ninguem@empresa.com.br");
        service.resend(null);
        user.setEmailVerified(true);
        service.resend("ana@empresa.com.br");

        verifyNoInteractions(events);
        verify(verifications, never()).save(any());
    }

    private String sentCode() {
        ArgumentCaptor<VerificationCodeIssued> event = ArgumentCaptor.forClass(VerificationCodeIssued.class);
        verify(events, atLeastOnce()).publishEvent(event.capture());
        assertThat(event.getValue().email()).isEqualTo("ana@empresa.com.br");
        assertThat(event.getValue().validMinutes()).isEqualTo(10);
        assertThat(event.getValue().toString()).doesNotContain(event.getValue().code());
        return event.getValue().code();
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
