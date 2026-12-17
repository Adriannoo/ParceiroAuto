package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.NotBlank;

public record PasswordConfirmDTO(
        @NotBlank(message = "Informe a senha atual.") String currentPassword
) {
}
