package br.edu.uniamerica.parceiro_auto.controller.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EmailCodeDTO(
        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 50, message = "O e-mail deve conter no máximo 50 caracteres.")
        String login,

        @NotBlank(message = "Informe o código.")
        @Pattern(regexp = "\\s*\\d{6}\\s*", message = "O código tem 6 números.")
        String code
) {
}
