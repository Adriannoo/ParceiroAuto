package br.edu.uniamerica.parceiro_auto.service.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

// Envio real por SMTP (Gmail, SMTP2GO ou outro). Usuario, senha e remetente vem so das variaveis de ambiente.
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "smtp", matchIfMissing = true)
public class SmtpVerificationMailer implements VerificationMailer {

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpVerificationMailer(JavaMailSender mailSender, @Value("${app.mail.from:}") String from) {
        this.mailSender = mailSender;
        this.from = from;
        if (from.isBlank()) {
            log.warn("MAIL_FROM nao definido: o cadastro nao conseguira enviar o codigo de confirmacao");
        }
    }

    @Override
    public void send(String email, String subject, String text) {
        if (from.isBlank()) {
            // Sem remetente a mensagem nem chega a ser montada ("Could not parse mail").
            log.error("Falha ao enviar e-mail: MAIL_FROM nao definido");
            throw new MailDeliveryException();
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
            log.info("E-mail enviado");
        } catch (MailException ex) {
            // So o tipo do erro: a mensagem do servidor SMTP pode trazer o endereco de quem se cadastrou.
            log.error("Falha ao enviar e-mail: {}", ex.getMostSpecificCause().getClass().getSimpleName());
            throw new MailDeliveryException();
        }
    }
}
