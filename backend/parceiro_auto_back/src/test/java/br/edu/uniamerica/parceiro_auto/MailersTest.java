package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.mail.LogVerificationMailer;
import br.edu.uniamerica.parceiro_auto.service.mail.MailDeliveryException;
import br.edu.uniamerica.parceiro_auto.service.mail.SmtpVerificationMailer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// Montagem e falhas do e-mail do codigo, sem servidor SMTP de verdade.
class MailersTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);

    @Test
    void smtpSendsOnlyTheCodeAndTheValidity() {
        new SmtpVerificationMailer(sender, "contato@parceiroauto.com.br").sendCode("ana@empresa.com.br", "123456", 10);

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getFrom()).isEqualTo("contato@parceiroauto.com.br");
        assertThat(message.getValue().getTo()).containsExactly("ana@empresa.com.br");
        assertThat(message.getValue().getSubject()).startsWith("123456");
        assertThat(message.getValue().getText()).contains("123456").contains("10 minutos").startsWith("Olá!");
    }

    @Test
    void smtpWithoutSenderOrWithServerErrorBecomesMailDeliveryException() {
        assertThatThrownBy(() -> new SmtpVerificationMailer(sender, "").sendCode("ana@empresa.com.br", "123456", 10))
                .isInstanceOf(MailDeliveryException.class);
        verify(sender, never()).send(any(SimpleMailMessage.class));

        doThrow(new MailSendException("535 auth")).when(sender).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> new SmtpVerificationMailer(sender, "contato@parceiroauto.com.br")
                .sendCode("ana@empresa.com.br", "123456", 10))
                .isInstanceOf(MailDeliveryException.class);
    }

    @Test
    void logModeOnlyWritesToTheConsole() {
        assertThatCode(() -> new LogVerificationMailer().sendCode("ana@empresa.com.br", "123456", 10))
                .doesNotThrowAnyException();
    }
}
