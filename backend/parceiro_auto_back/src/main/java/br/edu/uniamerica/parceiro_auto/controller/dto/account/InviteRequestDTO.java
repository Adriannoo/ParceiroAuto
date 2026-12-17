package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Convite: e-mail e papel (OWNER, MANAGER ou VIEWER).
public record InviteRequestDTO(
        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 50, message = "O e-mail deve ter no máximo 50 caracteres.")
        @Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[A-Za-z]{2,}$", message = "Informe um e-mail válido, como nome@empresa.com.br.")
        String email,
        @NotBlank(message = "Escolha o papel.") String role
) {
}
