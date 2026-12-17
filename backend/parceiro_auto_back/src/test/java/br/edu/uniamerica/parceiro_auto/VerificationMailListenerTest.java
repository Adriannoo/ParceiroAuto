package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.mail.MailDeliveryException;
import br.edu.uniamerica.parceiro_auto.service.mail.MailRequested;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailListener;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

class VerificationMailListenerTest {

    private final VerificationMailer mailer = mock(VerificationMailer.class);
    private final VerificationMailListener listener = new VerificationMailListener(mailer);
    private final MailRequested mail = new MailRequested("ana@empresa.com.br", "123456 é o seu código", "texto 123456");

    @Test
    void sendsTheMailOfTheEvent() {
        listener.send(mail);

        verify(mailer).send("ana@empresa.com.br", "123456 é o seu código", "texto 123456");
    }

    @Test
    void eventTextNeverShowsTheCodeOrTheEmail() {
        assertThat(mail.toString()).doesNotContain("123456").doesNotContain("ana@");
    }

    @Test
    void smtpFailureIsLoggedAndDoesNotEscapeTheBackgroundThread() {
        doThrow(new MailDeliveryException()).when(mailer).send(any(), any(), any());

        assertThatCode(() -> listener.send(mail)).doesNotThrowAnyException();
    }
}
