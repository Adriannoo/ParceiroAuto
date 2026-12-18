package br.edu.uniamerica.parceiro_auto.service.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

// Envio real por SMTP (Gmail, SMTP2GO ou outro). Usuario, senha e remetente vem so das variaveis de ambiente.
// Sem qualquer um deles a aplicacao nem sobe: antes ela subia e todo codigo "enviado" se perdia em silencio.
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "smtp", matchIfMissing = true)
public class SmtpVerificationMailer implements VerificationMailer {

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpVerificationMailer(JavaMailSender mailSender,
                                  @Value("${app.mail.from:}") String from,
                                  @Value("${spring.mail.username:}") String username,
                                  @Value("${spring.mail.password:}") String password) {
        List<String> missing = new ArrayList<>();
        if (from.isBlank()) missing.add("MAIL_FROM");
        if (username.isBlank()) missing.add("MAIL_USERNAME");
        if (password.isBlank()) missing.add("MAIL_PASSWORD");
        if (!missing.isEmpty()) {
            // So os nomes das variaveis: nenhum valor aparece na mensagem.
            throw new IllegalStateException("E-mail sem configuracao: defina " + String.join(", ", missing)
                    + " no ambiente (ou use MAIL_MODE=log, so para desenvolver)");
        }
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(String email, String subject, String text) {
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
