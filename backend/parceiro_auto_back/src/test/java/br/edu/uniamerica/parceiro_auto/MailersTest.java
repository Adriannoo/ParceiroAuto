package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;
import br.edu.uniamerica.parceiro_auto.service.mail.LogVerificationMailer;
import br.edu.uniamerica.parceiro_auto.service.mail.MailDeliveryException;
import br.edu.uniamerica.parceiro_auto.service.mail.MailRequested;
import br.edu.uniamerica.parceiro_auto.service.mail.MailTemplates;
import br.edu.uniamerica.parceiro_auto.service.mail.SmtpVerificationMailer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// Montagem, textos e falhas dos e-mails, sem servidor SMTP de verdade.
class MailersTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);

    @Test
    void smtpSendsSubjectAndTextAsGiven() {
        new SmtpVerificationMailer(sender, "contato@parceiroauto.com.br").send("ana@empresa.com.br", "Assunto", "Texto");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getFrom()).isEqualTo("contato@parceiroauto.com.br");
        assertThat(message.getValue().getTo()).containsExactly("ana@empresa.com.br");
        assertThat(message.getValue().getSubject()).isEqualTo("Assunto");
        assertThat(message.getValue().getText()).isEqualTo("Texto");
    }

    @Test
    void smtpWithoutSenderOrWithServerErrorBecomesMailDeliveryException() {
        assertThatThrownBy(() -> new SmtpVerificationMailer(sender, "").send("ana@empresa.com.br", "A", "T"))
                .isInstanceOf(MailDeliveryException.class);
        verify(sender, never()).send(any(SimpleMailMessage.class));

        doThrow(new MailSendException("535 auth")).when(sender).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> new SmtpVerificationMailer(sender, "contato@parceiroauto.com.br")
                .send("ana@empresa.com.br", "A", "T"))
                .isInstanceOf(MailDeliveryException.class);
    }

    @Test
    void logModeOnlyWritesToTheConsole() {
        assertThatCode(() -> new LogVerificationMailer().send("ana@empresa.com.br", "A", "T"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(CodePurpose.class)
    void everyCodeMailStartsWithTheCodeAndSaysHowLongItLasts(CodePurpose purpose) {
        MailRequested mail = MailTemplates.code("ana@empresa.com.br", purpose, "123456");

        assertThat(mail.email()).isEqualTo("ana@empresa.com.br");
        assertThat(mail.subject()).startsWith("123456 ");
        assertThat(mail.text()).startsWith("Olá!").contains("123456")
                .contains(purpose == CodePurpose.OWNER_RECOVERY ? "24 horas" : "10 minutos");
    }

    @Test
    void noticesGoToTheGivenAddressWithFixedText() {
        assertThat(MailTemplates.passwordChanged("a@b.com").text()).contains("senha").contains("Esqueci a senha");
        assertThat(MailTemplates.emailChanged("a@b.com").email()).isEqualTo("a@b.com");
        assertThat(MailTemplates.ownerRecoveryRequested("a@b.com").text()).contains("cancelado");
        assertThat(MailTemplates.invite("a@b.com").subject()).contains("convidado");
    }
}
