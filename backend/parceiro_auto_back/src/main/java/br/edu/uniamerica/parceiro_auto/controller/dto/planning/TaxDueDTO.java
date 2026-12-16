package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

// Um DAS em aberto: mes de competencia, vencimento e valor guardado para ele.
public record TaxDueDTO(YearMonth competence, LocalDate dueDate, BigDecimal amount) {}
