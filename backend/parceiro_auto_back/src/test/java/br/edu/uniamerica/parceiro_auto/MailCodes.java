package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import org.mockito.ArgumentCaptor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

// Le o codigo do ultimo e-mail enviado para o endereco (o assunto comeca com os 6 digitos).
final class MailCodes {

    private MailCodes() {
    }

    static String lastCode(VerificationMailer mailer, String email) {
        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        // O envio e assincrono (depois do commit): espera ate a chamada chegar.
        verify(mailer, timeout(5000).atLeastOnce()).send(eq(email.toLowerCase()), subject.capture(), any());
        return subject.getAllValues().reversed().stream()
                .filter(s -> s.matches("^\\d{6} .*"))
                .findFirst().orElseThrow()
                .substring(0, 6);
    }
}
