package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// Calendario puro das ocorrencias de uma recorrencia, sem banco e sem relogio.
// A ocorrencia n e sempre calculada a partir da data inicial (inicio + n periodos),
// e nao somando um periodo a data anterior: assim 31/01 vira 28/02 e depois 31/03,
// em vez de ficar preso no dia 28 para sempre.
public final class RecurrenceSchedule {

    private RecurrenceSchedule() {
    }

    // Ocorrencia de numero n (0 = a propria data inicial).
    public static LocalDate occurrence(LocalDate start, RecurrenceFrequency frequency, long n) {
        return switch (frequency) {
            case DAILY -> start.plusDays(n);
            case WEEKLY -> start.plusWeeks(n);
            case MONTHLY -> start.plusMonths(n);
            case YEARLY -> start.plusYears(n);
        };
    }

    // Primeira ocorrencia no dia informado ou depois dele; null se a regra ja terminou.
    public static LocalDate firstOnOrAfter(LocalDate start, RecurrenceFrequency frequency,
                                           LocalDate endDate, LocalDate day) {
        long n = 0;
        LocalDate next = start;
        while (next.isBefore(day)) {
            n++;
            next = occurrence(start, frequency, n);
        }
        return isAfterEnd(next, endDate) ? null : next;
    }

    // Ocorrencias depois de "after" (exclusivo) ate "until" (inclusivo), em ordem,
    // nunca a ocorrencia 0 (ela e a movimentacao original) e no maximo "limit" datas.
    public static List<LocalDate> between(LocalDate start, RecurrenceFrequency frequency, LocalDate endDate,
                                          LocalDate after, LocalDate until, int limit) {
        List<LocalDate> dates = new ArrayList<>();
        long n = 1;
        LocalDate next = occurrence(start, frequency, n);
        while (!next.isAfter(until) && !isAfterEnd(next, endDate) && dates.size() < limit) {
            if (next.isAfter(after)) {
                dates.add(next);
            }
            n++;
            next = occurrence(start, frequency, n);
        }
        return dates;
    }

    private static boolean isAfterEnd(LocalDate date, LocalDate endDate) {
        return endDate != null && date.isAfter(endDate);
    }
}
