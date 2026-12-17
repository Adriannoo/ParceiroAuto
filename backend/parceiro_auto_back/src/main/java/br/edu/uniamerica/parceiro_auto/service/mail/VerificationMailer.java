package br.edu.uniamerica.parceiro_auto.service.mail;

// Entrega os e-mails do sistema. Em producao vai por SMTP; em testes e no desenvolvimento, so no log.
// Os textos vem de MailTemplates e nao levam nada digitado por usuarios, para nao servirem de canal de golpe.
public interface VerificationMailer {

    void send(String email, String subject, String text);
}
