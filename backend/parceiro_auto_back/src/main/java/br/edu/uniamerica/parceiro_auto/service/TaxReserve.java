package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxDueDTO;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

// Calculo puro do cofrinho do imposto, sem banco e sem relogio.
// Cada mes de competencia gera um DAS que vence no mes seguinte. O valor e fixo (MEI) ou uma
// aliquota sobre as entradas do mes (Simples), contando as ja lancadas e as previstas pelas recorrencias.
// O DAS de um mes passa a ser guardado no primeiro dia desse mes e sai do cofrinho quando o dono
// marca como pago ou quando o vencimento passa.
public final class TaxReserve {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record Setting(TaxMode mode, BigDecimal amount, int dueDay, YearMonth paidThrough) {}

    public record Entry(LocalDate date, BigDecimal value) {}

    private TaxReserve() {
    }

    // DAS em aberto do mes anterior ao de hoje ate o mes do horizonte.
    public static List<TaxDueDTO> dues(Setting setting, List<Entry> entries, LocalDate today, LocalDate horizon) {
        List<TaxDueDTO> result = new ArrayList<>();
        YearMonth last = YearMonth.from(horizon);
        for (YearMonth month = YearMonth.from(today).minusMonths(1); !month.isAfter(last); month = month.plusMonths(1)) {
            LocalDate dueDate = month.plusMonths(1).atDay(setting.dueDay());
            boolean paid = setting.paidThrough() != null && !month.isAfter(setting.paidThrough());
            if (!dueDate.isBefore(today) && !paid) {
                result.add(new TaxDueDTO(month, dueDate, accrued(setting, entries, month)));
            }
        }
        return result;
    }

    // Quanto do saldo ja e do imposto nesse dia: os DAS cujo mes ja comecou.
    public static BigDecimal reservedOn(List<TaxDueDTO> dues, LocalDate day) {
        return dues.stream()
                .filter(due -> !due.competence().atDay(1).isAfter(day))
                .map(TaxDueDTO::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal accrued(Setting setting, List<Entry> entries, YearMonth month) {
        if (setting.mode() == TaxMode.FIXO) {
            return setting.amount();
        }
        BigDecimal revenue = entries.stream()
                .filter(entry -> YearMonth.from(entry.date()).equals(month))
                .map(Entry::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return revenue.multiply(setting.amount()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
