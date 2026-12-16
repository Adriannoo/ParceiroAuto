package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import java.math.BigDecimal;
import java.time.LocalDate;

// Resposta do "posso gastar?": se cabe, como fica o pior dia e, se nao cabe, o primeiro dia em que cabe
// (null se nao cabe dentro do horizonte).
public record SpendAnswerDTO(
        boolean fits,
        BigDecimal value,
        LocalDate date,
        BigDecimal lowestBalance,
        LocalDate lowestDate,
        LocalDate firstNegativeDate,
        LocalDate earliestFitDate
) {}
