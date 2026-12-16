package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ReconcileRequestDTO(
        @NotNull(message = "Informe o saldo que aparece no banco.")
        @Digits(integer = 17, fraction = 2, message = "O saldo deve ter no maximo 2 casas decimais.")
        @Schema(description = "Saldo real, como aparece no app do banco", example = "4320.15")
        BigDecimal realBalance
) {}
