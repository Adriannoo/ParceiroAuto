package br.edu.uniamerica.parceiro_auto.service.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// So para testes e desenvolvimento local (app.mail.mode=log): a mensagem aparece no console.
// Nunca usar em producao.
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "log")
public class LogVerificationMailer implements VerificationMailer {

    @Override
    public void send(String email, String subject, String text) {
        log.warn("[app.mail.mode=log] E-mail para {}: {}", email, subject);
    }
}
