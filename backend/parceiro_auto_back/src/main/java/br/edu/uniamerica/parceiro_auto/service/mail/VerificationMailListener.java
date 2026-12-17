package br.edu.uniamerica.parceiro_auto.service.mail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia o codigo so depois que o cadastro (ou o reenvio) foi gravado, numa thread separada.
 * Assim a tela nao espera o servidor SMTP. Se o envio falhar, a conta continua pendente
 * e a pessoa pede outro codigo pela tela ("Reenviar codigo").
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VerificationMailListener {

    private final VerificationMailer mailer;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void send(VerificationCodeIssued event) {
        try {
            mailer.sendCode(event.email(), event.name(), event.code(), event.validMinutes());
        } catch (MailDeliveryException ex) {
            // O SmtpVerificationMailer ja registrou o motivo; aqui so impede que a falha se perca.
            log.warn("Codigo nao enviado; a pessoa pode pedir outro pela tela");
        }
    }
}
