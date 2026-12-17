package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.NotBlank;

public record RoleRequestDTO(
        @NotBlank(message = "Escolha o papel.") String role
) {
}
