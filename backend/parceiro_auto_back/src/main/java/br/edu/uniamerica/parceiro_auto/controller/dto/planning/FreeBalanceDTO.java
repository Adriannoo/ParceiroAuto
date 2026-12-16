package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// Saldo de todas as contas, quanto ja e do imposto e o que sobra de fato para o dono.
public record FreeBalanceDTO(
        BigDecimal bankBalance,
        BigDecimal taxReserved,
        BigDecimal freeBalance,
        boolean taxConfigured,
        List<TaxDueDTO> dues,
        BigDecimal lowestFreeBalance,
        LocalDate lowestFreeDate
) {}
