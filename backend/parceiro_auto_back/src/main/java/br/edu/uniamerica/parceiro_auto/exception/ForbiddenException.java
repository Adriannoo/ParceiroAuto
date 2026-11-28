package br.edu.uniamerica.parceiro_auto.exception;

// O recurso existe, mas pertence a outro usuario. O GlobalExceptionHandler transforma em 403.
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
