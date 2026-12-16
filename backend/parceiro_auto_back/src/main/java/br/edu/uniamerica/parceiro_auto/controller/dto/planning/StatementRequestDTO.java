package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StatementRequestDTO(
        @NotBlank(message = "Cole o extrato.")
        @Size(max = 500_000, message = "O extrato deve ter no maximo 500 mil caracteres.")
        @Schema(description = "Conteudo de um arquivo OFX ou linhas 'data;descricao;valor'",
                example = "05/12/2026;PIX ENVIADO POSTO SHELL;-120,00")
        String text
) {}
