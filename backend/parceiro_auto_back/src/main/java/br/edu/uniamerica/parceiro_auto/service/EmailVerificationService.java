package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.exception.InvalidVerificationCodeException;
import br.edu.uniamerica.parceiro_auto.repository.EmailVerificationRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationCodeIssued;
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

/**
 * Confirmacao do e-mail por codigo de 6 digitos.
 * Regras: vale 10 minutos, aceita 5 tentativas e so pode ser reenviado a cada 60 segundos.
 * O banco guarda apenas o hash do codigo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class EmailVerificationService {

    public static final int VALID_MINUTES = 10;
    static final int MAX_ATTEMPTS = 5;
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);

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
        issue(user, new EmailVerification());
    }

    /**
     * Reenvia o codigo. A resposta para quem chama e sempre a mesma (existindo a conta ou nao),
     * para a rota nao servir de consulta de e-mails cadastrados.
     */
    public void resend(String login) {
        User user = findUser(login);
        if (user == null || user.isEmailVerified()) {
            return;
        }
        EmailVerification verification = verificationRepository.findByUser(user).orElseGet(EmailVerification::new);
        if (verification.getSentAt() != null && now().isBefore(verification.getSentAt().plus(RESEND_COOLDOWN))) {
            log.info("Reenvio ignorado: usuario id:({}) pediu antes de {}s", user.getId(), RESEND_COOLDOWN.toSeconds());
            return;
        }
        issue(user, verification);
    }

    // Confere o codigo. A tentativa errada e gravada mesmo com a excecao (noRollbackFor).
    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public User confirm(String login, String code) {
        User user = findUser(login);
        if (user == null || user.isEmailVerified()) {
            throw new InvalidVerificationCodeException(INVALID);
        }
        EmailVerification verification = verificationRepository.findForCheck(user)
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

        user.setEmailVerified(true);
        verificationRepository.delete(verification);
        log.info("E-mail confirmado para usuario id:({})", user.getId());
        return user;
    }

    private void issue(User user, EmailVerification verification) {
        String code = "%06d".formatted(random.nextInt(1_000_000));
        Instant now = now();
        verification.setUser(user);
        verification.setCodeHash(passwordEncoder.encode(code));
        verification.setSentAt(now);
        verification.setExpiresAt(now.plus(Duration.ofMinutes(VALID_MINUTES)));
        verification.setAttempts(0);
        verificationRepository.save(verification);
        events.publishEvent(new VerificationCodeIssued(user.getLogin(),
                user.getName() == null ? user.getLogin() : user.getName(), code, VALID_MINUTES));
    }

    private User findUser(String login) {
        return login == null || login.isBlank() ? null : userRepository.findByLogin(login.trim());
    }

    private Instant now() {
        return clock.instant();
    }
}
