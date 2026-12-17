package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.UserCompany;
import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.exception.InvalidVerificationCodeException;
import br.edu.uniamerica.parceiro_auto.repository.CompanyInviteRepository;
import br.edu.uniamerica.parceiro_auto.repository.EmailVerificationRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.mail.MailTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.List;

/**
 * A conta de quem entra: senha, sessoes, e-mail, nome e exclusao.
 * Trocar ou recuperar a senha soma 1 na versao da sessao: os tokens dos outros aparelhos deixam de valer.
 * Os pedidos publicos (senha nova, entrar com codigo) respondem igual existindo a conta ou nao.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AccountService {

    static final String WRONG_PASSWORD = "Senha atual incorreta.";
    static final String EMAIL_IN_USE = "Este e-mail já é usado por outra conta.";
    static final String SAME_EMAIL = "Este já é o seu e-mail.";

    private final UserRepository userRepository;
    private final UserCompanyRepository userCompanyRepository;
    private final EmailVerificationRepository verificationRepository;
    private final CompanyInviteRepository inviteRepository;
    private final EmailVerificationService codes;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public User requireUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sessao expirada. Entre novamente."));
    }

    // Login com senha deu certo: registra a hora e cancela uma recuperacao pelo dono que ainda estava pendente.
    public User recordLogin(Long userId) {
        User user = requireUser(userId);
        user.setLastLoginAt(clock.instant());
        codes.cancelOwnerRecovery(user);
        return user;
    }

    public User changePassword(Long userId, String currentPassword, String newPassword) {
        User user = requireUser(userId);
        requireCurrentPassword(user, currentPassword);
        setPassword(user, newPassword);
        log.info("Senha trocada pelo usuario id:({})", user.getId());
        return user;
    }

    // "Sair de todos os aparelhos": o aparelho atual recebe um token novo e continua dentro.
    public User logoutEverywhere(Long userId) {
        User user = requireUser(userId);
        user.setSessionVersion(user.getSessionVersion() + 1);
        log.info("Sessoes encerradas pelo usuario id:({})", user.getId());
        return user;
    }

    /** Pede o codigo para criar senha nova. Sem resposta diferente para conta inexistente ou nao confirmada. */
    public void requestPasswordReset(String login) {
        User user = verifiedUser(login);
        if (user != null) {
            codes.requestCode(user, CodePurpose.RESET_PASSWORD, null);
        }
    }

    /**
     * Codigo + senha nova. Tambem conclui a recuperacao pedida pelo dono da empresa: nesse caso
     * o e-mail informado e o endereco novo, que passa a ser o login.
     */
    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public User confirmPasswordReset(String login, String code, String newPassword) {
        User user = verifiedUser(login);
        if (user != null) {
            codes.consume(user, CodePurpose.RESET_PASSWORD, code);
            setPassword(user, newPassword);
            user.setLastLoginAt(clock.instant());
            log.info("Senha nova criada com codigo pelo usuario id:({})", user.getId());
            return user;
        }
        User recovering = codes.findOwnerRecovery(login)
                .orElseThrow(() -> new InvalidVerificationCodeException(EmailVerificationService.INVALID));
        EmailVerification used = codes.consume(recovering, CodePurpose.OWNER_RECOVERY, code);
        String newLogin = UserService.normalizeLogin(used.getTargetEmail());
        if (userRepository.findByLogin(newLogin) != null) {
            throw new BusinessRuleException(EMAIL_IN_USE);
        }
        String oldLogin = recovering.getLogin();
        recovering.setLogin(newLogin);
        recovering.setEmailVerified(true);
        setPassword(recovering, newPassword);
        recovering.setLastLoginAt(clock.instant());
        events.publishEvent(MailTemplates.emailChanged(oldLogin));
        log.info("Acesso recuperado pelo dono para usuario id:({})", recovering.getId());
        return recovering;
    }

    public void requestLoginCode(String login) {
        User user = verifiedUser(login);
        if (user != null) {
            codes.requestCode(user, CodePurpose.LOGIN, null);
        }
    }

    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public User confirmLoginCode(String login, String code) {
        User user = verifiedUser(login);
        if (user == null) {
            throw new InvalidVerificationCodeException(EmailVerificationService.INVALID);
        }
        codes.consume(user, CodePurpose.LOGIN, code);
        user.setLastLoginAt(clock.instant());
        log.info("Entrada com codigo do usuario id:({})", user.getId());
        return user;
    }

    public User rename(Long userId, String name) {
        User user = requireUser(userId);
        user.setName(name.trim());
        return user;
    }

    // Troca de e-mail: confere a senha e manda o codigo para o endereco novo. So vale depois do codigo.
    public void requestEmailChange(Long userId, String currentPassword, String newEmail) {
        User user = requireUser(userId);
        requireCurrentPassword(user, currentPassword);
        String target = UserService.normalizeLogin(newEmail);
        if (target.equals(user.getLogin())) {
            throw new IllegalArgumentException(SAME_EMAIL);
        }
        if (userRepository.findByLogin(target) != null) {
            throw new BusinessRuleException(EMAIL_IN_USE);
        }
        codes.requestCode(user, CodePurpose.CHANGE_EMAIL, target);
    }

    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public User confirmEmailChange(Long userId, String code) {
        User user = requireUser(userId);
        EmailVerification used = codes.consume(user, CodePurpose.CHANGE_EMAIL, code);
        String newLogin = used.getTargetEmail();
        if (userRepository.findByLogin(newLogin) != null) {
            throw new BusinessRuleException(EMAIL_IN_USE);
        }
        String oldLogin = user.getLogin();
        user.setLogin(newLogin);
        events.publishEvent(MailTemplates.emailChanged(oldLogin));
        log.info("E-mail trocado pelo usuario id:({})", user.getId());
        return user;
    }

    /**
     * Exclui a conta. Se a pessoa for a unica dona de alguma empresa, recusa e diz quais:
     * a empresa nao pode ficar sem dono. Nas empresas em que ela participa, so sai do vinculo.
     */
    public void deleteAccount(Long userId, String currentPassword) {
        User user = requireUser(userId);
        requireCurrentPassword(user, currentPassword);
        List<UserCompany> memberships = userCompanyRepository.findByUser(user);
        List<String> soleOwnerOf = memberships.stream()
                .filter(m -> m.getRole() == UserCompanyRole.OWNER)
                .filter(m -> userCompanyRepository.countByCompanyAndRole(m.getCompany(), UserCompanyRole.OWNER) == 1)
                .map(m -> m.getCompany().getTradeName())
                .toList();
        if (!soleOwnerOf.isEmpty()) {
            throw new BusinessRuleException("Você é o único dono de: " + String.join(", ", soleOwnerOf)
                    + ". Passe a posse para outra pessoa ou exclua a empresa antes de excluir a conta.");
        }
        userCompanyRepository.deleteAll(memberships);
        inviteRepository.clearInviter(user);
        verificationRepository.deleteByUser(user);
        userRepository.delete(user);
        log.info("Conta excluida: usuario id:({})", userId);
    }

    private void requireCurrentPassword(User user, String currentPassword) {
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException(WRONG_PASSWORD);
        }
    }

    private void setPassword(User user, String newPassword) {
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(clock.instant());
        user.setSessionVersion(user.getSessionVersion() + 1);
        events.publishEvent(MailTemplates.passwordChanged(user.getLogin()));
    }

    private User verifiedUser(String login) {
        if (login == null || login.isBlank()) {
            return null;
        }
        User user = userRepository.findByLogin(UserService.normalizeLogin(login));
        return user != null && user.isEmailVerified() ? user : null;
    }
}
