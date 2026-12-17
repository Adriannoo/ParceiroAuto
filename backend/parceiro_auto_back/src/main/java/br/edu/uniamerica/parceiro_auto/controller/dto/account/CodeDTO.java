package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CodeDTO(
        @NotBlank(message = "Informe o código.")
        @Pattern(regexp = "\\s*\\d{6}\\s*", message = "O código tem 6 números.")
        String code
) {
}
