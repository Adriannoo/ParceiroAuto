package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record TaxSettingRequestDTO(
        @NotNull(message = "O modo do DAS e obrigatorio.")
        @Schema(description = "FIXO (MEI) ou PERCENTUAL (Simples)", example = "PERCENTUAL")
        TaxMode mode,

        @NotNull(message = "O valor do DAS e obrigatorio.")
        @PositiveOrZero(message = "O valor do DAS nao pode ser negativo.")
        @Digits(integer = 17, fraction = 2, message = "O valor deve ter no maximo 2 casas decimais.")
        @Schema(description = "FIXO: valor mensal em reais. PERCENTUAL: aliquota, 6.00 = 6%", example = "6.00")
        BigDecimal amount,

        @NotNull(message = "O dia de vencimento e obrigatorio.")
        @Min(value = 1, message = "O vencimento deve ficar entre 1 e 28.")
        @Max(value = 28, message = "O vencimento deve ficar entre 1 e 28.")
        @Schema(example = "20")
        Integer dueDay
) {}
