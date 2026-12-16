package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.DailyBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendAnswerDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxDueDTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Calculo puro do saldo livre (saldo previsto menos o imposto guardado) e do "posso gastar?".
public final class FreeBalance {

    private FreeBalance() {
    }

    // Soma o saldo previsto de todas as contas, dia a dia.
    public static List<DailyBalanceDTO> total(List<List<DailyBalanceDTO>> accounts) {
        Map<LocalDate, BigDecimal> sum = new TreeMap<>();
        for (List<DailyBalanceDTO> days : accounts) {
            for (DailyBalanceDTO day : days) {
                sum.merge(day.date(), day.balance(), BigDecimal::add);
            }
        }
        return sum.entrySet().stream().map(e -> new DailyBalanceDTO(e.getKey(), e.getValue())).toList();
    }

    // Saldo livre de cada dia: o previsto menos o que ja e do imposto naquele dia.
    public static List<DailyBalanceDTO> curve(List<DailyBalanceDTO> bank, List<TaxDueDTO> dues) {
        return bank.stream()
                .map(day -> new DailyBalanceDTO(day.date(),
                        day.balance().subtract(TaxReserve.reservedOn(dues, day.date()))))
                .toList();
    }

    // Simula uma saida de "value" em "date". Cabe se o saldo livre continuar >= 0 dali em diante.
    // Se nao cabe, procura o primeiro dia a partir de "date" em que caberia.
    public static SpendAnswerDTO check(List<DailyBalanceDTO> free, LocalDate date, BigDecimal value) {
        BigDecimal lowest = null;
        LocalDate lowestDate = null;
        LocalDate firstNegative = null;
        for (DailyBalanceDTO day : free) {
            BigDecimal balance = day.date().isBefore(date) ? day.balance() : day.balance().subtract(value);
            if (lowest == null || balance.compareTo(lowest) < 0) {
                lowest = balance;
                lowestDate = day.date();
            }
            if (firstNegative == null && balance.signum() < 0) {
                firstNegative = day.date();
            }
        }

        LocalDate earliest = earliestFit(free, date, value);
        boolean fits = date.equals(earliest);
        return new SpendAnswerDTO(fits, value, date, lowest, lowestDate, firstNegative, earliest);
    }

    // Menor saldo de cada dia ate o fim (de tras para frente); o primeiro dia >= date cujo minimo
    // aguenta a saida e a resposta.
    private static LocalDate earliestFit(List<DailyBalanceDTO> free, LocalDate date, BigDecimal value) {
        List<BigDecimal> suffixMin = new ArrayList<>(free.size());
        BigDecimal min = null;
        for (int i = free.size() - 1; i >= 0; i--) {
            BigDecimal balance = free.get(i).balance();
            min = min == null || balance.compareTo(min) < 0 ? balance : min;
            suffixMin.addFirst(min);
        }
        for (int i = 0; i < free.size(); i++) {
            if (!free.get(i).date().isBefore(date) && suffixMin.get(i).compareTo(value) >= 0) {
                return free.get(i).date();
            }
        }
        return null;
    }
}
