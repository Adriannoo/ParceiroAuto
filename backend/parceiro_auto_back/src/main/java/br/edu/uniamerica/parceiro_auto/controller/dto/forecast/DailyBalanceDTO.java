package br.edu.uniamerica.parceiro_auto.controller.dto.forecast;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyBalanceDTO(LocalDate date, BigDecimal balance) {}
