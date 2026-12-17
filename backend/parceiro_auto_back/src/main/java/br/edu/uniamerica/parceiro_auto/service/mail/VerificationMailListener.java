package br.edu.uniamerica.parceiro_auto.service.mail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia o e-mail so depois que a operacao foi gravada, numa thread separada.
 * Assim a tela nao espera o servidor SMTP. Se o envio falhar, a pessoa pede outro codigo pela tela.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VerificationMailListener {

    private final VerificationMailer mailer;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void send(MailRequested mail) {
        try {
            mailer.send(mail.email(), mail.subject(), mail.text());
        } catch (MailDeliveryException ex) {
            // O SmtpVerificationMailer ja registrou o motivo; aqui so impede que a falha se perca.
            log.warn("E-mail nao enviado; a pessoa pode pedir outro codigo pela tela");
        }
    }
}
