package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.repository.CompanyInviteRepository;
import br.edu.uniamerica.parceiro_auto.repository.EmailVerificationRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.AccountService;
import br.edu.uniamerica.parceiro_auto.service.EmailVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// Casos de borda da conta que a rota real nao alcanca (o DTO ja barra antes).
class AccountServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final EmailVerificationService codes = mock(EmailVerificationService.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AccountService service = new AccountService(users, mock(UserCompanyRepository.class),
            mock(EmailVerificationRepository.class), mock(CompanyInviteRepository.class), codes, encoder,
            mock(ApplicationEventPublisher.class), Clock.systemUTC());

    @Test
    void missingAccountBehindAValidTokenIs401() {
        when(users.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireUser(9L)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Sessao expirada");
    }

    @Test
    void blankOrUnknownLoginsNeverAskForACode() {
        service.requestLoginCode(null);
        service.requestLoginCode(" ");
        service.requestLoginCode("ninguem@example.com");
        service.requestPasswordReset("ninguem@example.com");

        verify(codes, never()).requestCode(any(), any(), any());
    }

    @Test
    void nullCurrentPasswordIsWrong() {
        User user = new User();
        user.setPassword(encoder.encode("Senha@123"));
        when(users.findById(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.changePassword(1L, null, "Nova@1234")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ownerRecoveryToAnAddressTakenMeanwhileIsRefused() {
        User member = new User();
        member.setId(3L);
        member.setLogin("antigo@example.com");
        EmailVerification used = new EmailVerification();
        used.setTargetEmail("novo@example.com");
        when(codes.findOwnerRecovery("novo@example.com")).thenReturn(Optional.of(member));
        when(codes.consume(member, CodePurpose.OWNER_RECOVERY, "123456")).thenReturn(used);
        when(users.findByLogin("novo@example.com")).thenReturn(new User());

        assertThatThrownBy(() -> service.confirmPasswordReset("novo@example.com", "123456", "Nova@1234"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
