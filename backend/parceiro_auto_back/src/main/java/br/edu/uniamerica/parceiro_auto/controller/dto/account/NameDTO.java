package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NameDTO(
        @NotBlank(message = "Informe o nome.") @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres.") String name
) {
}
