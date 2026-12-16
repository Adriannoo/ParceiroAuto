package br.edu.uniamerica.parceiro_auto.controller.dto.forecast;

import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

// Uma ocorrencia futura de recorrencia que entra na previsao.
public record ForecastMovementDTO(
        LocalDate date,
        String description,
        TransactionType type,
        BigDecimal value
) {}
