package br.edu.uniamerica.parceiro_auto.controller.dto.forecast;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// Previsao de uma conta: saldo de hoje, saldo dia a dia e o primeiro dia negativo (ou null).
public record AccountForecastDTO(
        Long bankAccountId,
        String bankName,
        boolean defaultAccount,
        BigDecimal currentBalance,
        BigDecimal lowestBalance,
        LocalDate lowestBalanceDate,
        LocalDate firstNegativeDate,
        List<DailyBalanceDTO> days,
        List<ForecastMovementDTO> movements
) {}
