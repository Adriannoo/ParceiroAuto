package br.edu.uniamerica.parceiro_auto.service.mail;

// O servidor de e-mail recusou ou nao respondeu. O VerificationMailListener registra e segue.
public class MailDeliveryException extends RuntimeException {
    public MailDeliveryException() {
        super("Não foi possível enviar o código agora. Tente de novo em instantes.");
    }
}
