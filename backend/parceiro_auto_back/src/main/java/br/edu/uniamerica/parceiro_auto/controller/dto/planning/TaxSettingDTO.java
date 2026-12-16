package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;

import java.math.BigDecimal;
import java.time.YearMonth;

// configured=false: a empresa ainda nao informou como paga o DAS; mode e dueDay vem sugeridos.
public record TaxSettingDTO(
        boolean configured,
        TaxMode mode,
        BigDecimal amount,
        int dueDay,
        YearMonth paidThrough
) {}
