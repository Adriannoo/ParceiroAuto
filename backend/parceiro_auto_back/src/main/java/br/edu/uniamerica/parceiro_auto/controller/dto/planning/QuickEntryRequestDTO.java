package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuickEntryRequestDTO(
        @NotBlank(message = "Escreva o lancamento.")
        @Size(max = 255, message = "O texto deve ter no maximo 255 caracteres.")
        @Schema(example = "gasolina 120 ontem itau")
        String text
) {}
