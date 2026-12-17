package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginCodeDTO(
        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 50, message = "O e-mail deve ter no máximo 50 caracteres.")
        @Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[A-Za-z]{2,}$", message = "Informe um e-mail válido, como nome@empresa.com.br.")
        String login,
        @NotBlank(message = "Informe o código.")
        @Pattern(regexp = "\\s*\\d{6}\\s*", message = "O código tem 6 números.")
        String code
) {
}
