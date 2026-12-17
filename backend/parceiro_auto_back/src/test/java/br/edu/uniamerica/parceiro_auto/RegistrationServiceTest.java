package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.service.EmailVerificationService;
import br.edu.uniamerica.parceiro_auto.service.RegistrationService;
import br.edu.uniamerica.parceiro_auto.service.UserService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

// Quem pode assumir um e-mail que ja tem conta: so uma conta nunca confirmada e com mais de 24 h.
class RegistrationServiceTest {

    private final UserService users = mock(UserService.class);
    private final EmailVerificationService verification = mock(EmailVerificationService.class);
    private final RegistrationService service = new RegistrationService(users, verification);

    @Test
    void newEmailCreatesTheAccountAndStartsTheCode() {
        User created = new User();
        when(users.createUser("nova@empresa.com.br", "Senha@123", "Nova")).thenReturn(created);

        assertThat(service.register("nova@empresa.com.br", "Senha@123", "Nova")).isSameAs(created);
        verify(verification).start(created);
    }

    @Test
    void oldPendingAccountGetsTheNewPasswordAndANewCode() {
        User pending = account(false);
        when(verification.isReplaceable(pending)).thenReturn(true);

        assertThat(service.register("ana@empresa.com.br", "Nova@1234", "Ana")).isSameAs(pending);
        verify(users).replacePendingCredentials(pending, "Nova@1234", "Ana");
        verify(verification).restartPending(pending);
        verify(users, never()).createUser(any(), any(), any());
    }

    @Test
    void recentPendingOrConfirmedAccountStillConflicts() {
        User recent = account(false);
        when(verification.isReplaceable(recent)).thenReturn(false);
        when(users.createUser(any(), any(), any())).thenThrow(new BusinessRuleException("Já existe um usuário com esse login"));

        assertThatThrownBy(() -> service.register("ana@empresa.com.br", "Nova@1234", "Ana"))
                .isInstanceOf(BusinessRuleException.class);
        recent.setEmailVerified(true);
        assertThatThrownBy(() -> service.register("ana@empresa.com.br", "Nova@1234", "Ana"))
                .isInstanceOf(BusinessRuleException.class);
        verify(users, never()).replacePendingCredentials(any(), any(), any());
    }

    private User account(boolean verified) {
        User user = new User();
        user.setId(3L);
        user.setLogin("ana@empresa.com.br");
        user.setEmailVerified(verified);
        when(users.findByLogin("ana@empresa.com.br")).thenReturn(user);
        return user;
    }
}
