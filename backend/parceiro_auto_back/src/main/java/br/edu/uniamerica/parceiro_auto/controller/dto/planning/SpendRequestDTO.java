package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SpendRequestDTO(
        @NotNull(message = "O valor e obrigatorio.")
        @Positive(message = "O valor deve ser maior que zero.")
        @Digits(integer = 17, fraction = 2, message = "O valor deve ter no maximo 2 casas decimais.")
        @Schema(example = "3000.00")
        BigDecimal value,

        @NotNull(message = "A data e obrigatoria.")
        @Schema(example = "2026-12-20")
        LocalDate date
) {}
