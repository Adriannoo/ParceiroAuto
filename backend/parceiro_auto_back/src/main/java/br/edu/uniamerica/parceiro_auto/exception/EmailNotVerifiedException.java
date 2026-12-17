package br.edu.uniamerica.parceiro_auto.exception;

// Login certo, mas o e-mail ainda nao foi confirmado. O GlobalExceptionHandler transforma em 403
// com dados = "EMAIL_NAO_CONFIRMADO", para o front abrir a tela do codigo.
public class EmailNotVerifiedException extends RuntimeException {
    public static final String REASON = "EMAIL_NAO_CONFIRMADO";

    public EmailNotVerifiedException() {
        super("Confirme seu e-mail para entrar. Enviamos um código para a sua caixa de entrada.");
    }
}
