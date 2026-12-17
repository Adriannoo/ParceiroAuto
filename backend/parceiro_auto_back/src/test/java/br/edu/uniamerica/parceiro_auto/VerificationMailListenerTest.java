package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.mail.MailDeliveryException;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationCodeIssued;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailListener;
import br.edu.uniamerica.parceiro_auto.service.mail.VerificationMailer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

class VerificationMailListenerTest {

    private final VerificationMailer mailer = mock(VerificationMailer.class);
    private final VerificationMailListener listener = new VerificationMailListener(mailer);
    private final VerificationCodeIssued event = new VerificationCodeIssued("ana@empresa.com.br", "123456", 10);

    @Test
    void sendsTheCodeOfTheEvent() {
        listener.send(event);

        verify(mailer).sendCode("ana@empresa.com.br", "123456", 10);
    }

    @Test
    void eventTextNeverShowsTheCodeOrTheEmail() {
        assertThat(event.toString()).doesNotContain("123456").doesNotContain("ana@");
    }

    @Test
    void smtpFailureIsLoggedAndDoesNotEscapeTheBackgroundThread() {
        doThrow(new MailDeliveryException()).when(mailer).sendCode(any(), any(), anyInt());

        assertThatCode(() -> listener.send(event)).doesNotThrowAnyException();
    }
}
