package br.edu.uniamerica.parceiro_auto.exception;

// Codigo errado, vencido ou com tentativas esgotadas. Vira 400 pelo handler de IllegalArgumentException.
public class InvalidVerificationCodeException extends IllegalArgumentException {
    public InvalidVerificationCodeException(String message) {
        super(message);
    }
}
