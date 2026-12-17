package br.edu.uniamerica.parceiro_auto.service.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// So para testes e desenvolvimento local (app.mail.mode=log): o codigo aparece no console.
// Nunca usar em producao.
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "log")
public class LogVerificationMailer implements VerificationMailer {

    @Override
    public void sendCode(String email, String name, String code, int validMinutes) {
        log.warn("[app.mail.mode=log] Codigo de confirmacao para {}: {} (vale {} min)", email, code, validMinutes);
    }
}
