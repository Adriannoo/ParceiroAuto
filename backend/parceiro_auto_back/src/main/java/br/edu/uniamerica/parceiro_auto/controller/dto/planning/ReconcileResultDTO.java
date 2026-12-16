package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import java.math.BigDecimal;
import java.util.List;

// difference = saldo real - saldo do sistema. Zero: bateu.
public record ReconcileResultDTO(
        Long bankAccountId,
        BigDecimal systemBalance,
        BigDecimal realBalance,
        BigDecimal difference,
        List<ReconcileHintDTO> hints
) {}
