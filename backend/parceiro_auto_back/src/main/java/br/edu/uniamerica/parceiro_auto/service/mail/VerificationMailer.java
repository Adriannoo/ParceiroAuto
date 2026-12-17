package br.edu.uniamerica.parceiro_auto.service.mail;

// Entrega o codigo de confirmacao. Em producao vai por SMTP; em testes e no desenvolvimento, so no log.
// O texto nao leva nada digitado no cadastro (nome), para o e-mail nao servir de canal de golpe.
public interface VerificationMailer {

    void sendCode(String email, String code, int validMinutes);
}
