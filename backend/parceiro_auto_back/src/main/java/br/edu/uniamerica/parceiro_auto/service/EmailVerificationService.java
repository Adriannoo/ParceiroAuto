package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;
import br.edu.uniamerica.parceiro_auto.exception.InvalidVerificationCodeException;
import br.edu.uniamerica.parceiro_auto.repository.EmailVerificationRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.mail.MailTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Codigos de 6 digitos enviados por e-mail: confirmar o cadastro, criar senha nova, entrar sem senha,
 * trocar o e-mail e recuperar o acesso pelo dono da empresa.
 * Regras comuns: 5 tentativas por codigo, um codigo novo so a cada 60 segundos e no maximo 3 por hora
 * (o codigo novo zera as tentativas, entao o teto por hora limita os palpites a 15 por hora).
 * Uma pessoa tem um codigo pendente por vez. O banco guarda apenas o hash do codigo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class EmailVerificationService {

    public static final int VALID_MINUTES = 10;
    static final int MAX_ATTEMPTS = 5;
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    static final int MAX_SENDS_PER_WINDOW = 3;
    static final Duration SEND_WINDOW = Duration.ofHours(1);
    // Depois disso, um cadastro novo com o mesmo e-mail assume a conta que nunca foi confirmada.
    static final Duration PENDING_REPLACEABLE_AFTER = Duration.ofHours(24);

    static final String INVALID = "Código inválido ou vencido. Confira o e-mail ou peça um novo código.";
    static final String TOO_MANY = "Muitas tentativas com este código. Peça um novo código.";

    private final EmailVerificationRepository verificationRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    // Chamado no cadastro, na mesma transacao. O e-mail sai depois do commit (VerificationMailListener).
    public void start(User user) {
        restart(user, new EmailVerification());
    }

    /** A conta nunca confirmada ja passou de 24 h desde o cadastro e pode ser assumida por outro cadastro. */
    @Transactional(readOnly = true)
    public boolean isReplaceable(User user) {
        return verificationRepository.findByUser(user)
                .map(v -> !now().isBefore(v.getCreatedAt().plus(PENDING_REPLACEABLE_AFTER)))
                .orElse(true);
    }

    // Cadastro novo por cima de uma conta pendente antiga: tudo recomeca, inclusive o teto de envios.
    public void restartPending(User user) {
        restart(user, verificationRepository.findByUser(user).orElseGet(EmailVerification::new));
    }

    private void restart(User user, EmailVerification verification) {
        Instant now = now();
        verification.setCreatedAt(now);
        verification.setWindowStartedAt(now);
        verification.setSends(0);
        issue(user, verification, CodePurpose.CONFIRM_EMAIL, null);
    }

    /**
     * Reenvia o codigo de confirmacao do cadastro. A resposta para quem chama e sempre a mesma
     * (existindo a conta ou nao), para a rota nao servir de consulta de e-mails cadastrados.
     */
    public void resend(String login) {
        User user = findUser(login);
        if (user == null || user.isEmailVerified()) {
            return;
        }
        requestCode(user, CodePurpose.CONFIRM_EMAIL, null);
    }

    // Confere o codigo do cadastro. A tentativa errada e gravada mesmo com a excecao (noRollbackFor).
    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public User confirm(String login, String code) {
        User user = findUser(login);
        if (user == null || user.isEmailVerified()) {
            throw new InvalidVerificationCodeException(INVALID);
        }
        consume(user, CodePurpose.CONFIRM_EMAIL, code);
        user.setEmailVerified(true);
        log.info("E-mail confirmado para usuario id:({})", user.getId());
        return user;
    }

    /**
     * Gera e envia um codigo para a finalidade pedida, respeitando o intervalo de 60 s e o teto por hora.
     * Devolve false quando o pedido foi ignorado por um desses limites.
     * Um pedido de recuperacao feito pelo dono ainda valido nao e trocado por outro tipo de codigo:
     * assim ninguem cancela a recuperacao so pedindo "esqueci a senha" com o e-mail antigo.
     */
    public boolean requestCode(User user, CodePurpose purpose, String targetEmail) {
        // Trava a pessoa, nao so o codigo: no primeiro pedido ainda nao existe linha de codigo para travar,
        // e dois cliques ao mesmo tempo tentavam criar duas (um deles voltava 409). Assim o segundo espera o
        // primeiro terminar e cai no intervalo de 60 s, como qualquer reenvio.
        userRepository.lockById(user.getId());
        EmailVerification verification = verificationRepository.findForCheck(user).orElse(null);
        if (verification == null) {
            verification = new EmailVerification();
            Instant now = now();
            verification.setCreatedAt(now);
            verification.setWindowStartedAt(now);
            verification.setSends(0);
            issue(user, verification, purpose, targetEmail);
            return true;
        }
        Instant now = now();
        if (verification.getPurpose() == CodePurpose.OWNER_RECOVERY && purpose != CodePurpose.OWNER_RECOVERY
                && now.isBefore(verification.getExpiresAt())) {
            log.info("Pedido de codigo ignorado: usuario id:({}) tem recuperacao pelo dono pendente", user.getId());
            return false;
        }
        if (now.isBefore(verification.getSentAt().plus(RESEND_COOLDOWN))) {
            log.info("Pedido de codigo ignorado: usuario id:({}) pediu antes de {}s", user.getId(), RESEND_COOLDOWN.toSeconds());
            return false;
        }
        if (!now.isBefore(verification.getWindowStartedAt().plus(SEND_WINDOW))) {
            verification.setWindowStartedAt(now);
            verification.setSends(0);
        }
        if (verification.getSends() >= MAX_SENDS_PER_WINDOW) {
            log.warn("Pedido de codigo ignorado: usuario id:({}) atingiu {} codigos na hora", user.getId(), MAX_SENDS_PER_WINDOW);
            return false;
        }
        issue(user, verification, purpose, targetEmail);
        return true;
    }

    /**
     * Confere e gasta o codigo. Devolve o registro (com o endereco novo, quando houver).
     * Quem chama precisa de noRollbackFor = InvalidVerificationCodeException na propria transacao,
     * senao a tentativa errada some no rollback.
     */
    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public EmailVerification consume(User user, CodePurpose purpose, String code) {
        EmailVerification verification = verificationRepository.findForCheck(user)
                .filter(v -> v.getPurpose() == purpose)
                .orElseThrow(() -> new InvalidVerificationCodeException(INVALID));

        if (verification.getAttempts() >= MAX_ATTEMPTS) {
            throw new InvalidVerificationCodeException(TOO_MANY);
        }
        if (now().isAfter(verification.getExpiresAt())) {
            throw new InvalidVerificationCodeException(INVALID);
        }
        if (code == null || !passwordEncoder.matches(code.trim(), verification.getCodeHash())) {
            verification.setAttempts(verification.getAttempts() + 1);
            log.warn("Codigo errado para usuario id:({}), tentativa {}", user.getId(), verification.getAttempts());
            throw new InvalidVerificationCodeException(
                    verification.getAttempts() >= MAX_ATTEMPTS ? TOO_MANY : INVALID);
        }
        verificationRepository.delete(verification);
        return verification;
    }

    // Recuperacao pelo dono: acha a conta pelo endereco novo, que ainda nao e login de ninguem.
    @Transactional(readOnly = true)
    public Optional<User> findOwnerRecovery(String newEmail) {
        if (newEmail == null || newEmail.isBlank()) {
            return Optional.empty();
        }
        return verificationRepository.findByPurposeAndTarget(CodePurpose.OWNER_RECOVERY, UserService.normalizeLogin(newEmail))
                .stream().map(EmailVerification::getUser).findFirst();
    }

    // A pessoa entrou com a propria senha: ela ainda tem acesso, entao a recuperacao pedida pelo dono cai.
    public void cancelOwnerRecovery(User user) {
        verificationRepository.findByUser(user)
                .filter(v -> v.getPurpose() == CodePurpose.OWNER_RECOVERY)
                .ifPresent(v -> {
                    verificationRepository.delete(v);
                    log.info("Recuperacao pelo dono cancelada: usuario id:({}) entrou com a senha", user.getId());
                });
    }

    private void issue(User user, EmailVerification verification, CodePurpose purpose, String targetEmail) {
        String code = "%06d".formatted(random.nextInt(1_000_000));
        Instant now = now();
        verification.setUser(user);
        verification.setPurpose(purpose);
        verification.setTargetEmail(targetEmail);
        verification.setCodeHash(passwordEncoder.encode(code));
        verification.setSentAt(now);
        verification.setExpiresAt(now.plus(purpose.validity()));
        verification.setAttempts(0);
        verification.setSends(verification.getSends() + 1);
        verificationRepository.save(verification);
        String recipient = targetEmail != null ? targetEmail : user.getLogin();
        events.publishEvent(MailTemplates.code(recipient, purpose, code));
    }

    private User findUser(String login) {
        return login == null || login.isBlank() ? null : userRepository.findByLogin(UserService.normalizeLogin(login));
    }

    private Instant now() {
        return clock.instant();
    }
}
