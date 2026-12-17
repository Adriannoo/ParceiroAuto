package br.edu.uniamerica.parceiro_auto.controller.dto.user;

// Resposta do cadastro: a conta existe, mas so entra depois de confirmar o codigo enviado.
public record VerificationPendingDTO(String login, int codeValidMinutes) {
}
