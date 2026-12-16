package br.edu.uniamerica.parceiro_auto.controller.dto.forecast;

import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

// Movimentacao criada automaticamente por uma regra de recorrencia.
public record GeneratedTransactionDTO(
        Long transactionId,
        String description,
        TransactionType type,
        BigDecimal value,
        LocalDate date,
        RecurrenceFrequency frequency
) {}
