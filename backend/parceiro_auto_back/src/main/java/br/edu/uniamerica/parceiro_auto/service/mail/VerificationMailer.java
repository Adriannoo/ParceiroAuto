package br.edu.uniamerica.parceiro_auto.service.mail;

// Entrega o codigo de confirmacao. Em producao vai por SMTP; em testes e no desenvolvimento, so no log.
public interface VerificationMailer {

    void sendCode(String email, String name, String code, int validMinutes);
}
