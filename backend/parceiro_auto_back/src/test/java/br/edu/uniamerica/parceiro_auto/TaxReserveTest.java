package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxDueDTO;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;
import br.edu.uniamerica.parceiro_auto.service.TaxReserve;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TaxReserveTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Test
    void fixedDasIsReservedEveryMonthFromTheFirstDayOfTheMonth() {
        var setting = new TaxReserve.Setting(TaxMode.FIXO, new BigDecimal("86.05"), 20, null);

        List<TaxDueDTO> dues = TaxReserve.dues(setting, List.of(), TODAY, TODAY.plusDays(90));

        // Novembro ainda nao venceu (20/12): continua guardado.
        assertThat(dues).extracting(TaxDueDTO::competence).containsExactly(YearMonth.of(2026, 11),
                YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2027, 2), YearMonth.of(2027, 3));
        assertThat(dues.getFirst().dueDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(TaxReserve.reservedOn(dues, TODAY)).isEqualByComparingTo("172.10");
        assertThat(TaxReserve.reservedOn(dues, LocalDate.of(2027, 2, 1))).isEqualByComparingTo("344.20");
    }

    @Test
    void percentageDasUsesTheEntriesOfEachMonthAndDropsOverdueMonths() {
        var setting = new TaxReserve.Setting(TaxMode.PERCENTUAL, new BigDecimal("6.00"), 20, null);
        LocalDate today = LocalDate.of(2026, 12, 21);
        var entries = List.of(
                new TaxReserve.Entry(LocalDate.of(2026, 11, 5), new BigDecimal("1000.00")),
                new TaxReserve.Entry(LocalDate.of(2026, 12, 3), new BigDecimal("2000.00")),
                new TaxReserve.Entry(LocalDate.of(2026, 12, 28), new BigDecimal("500.00")),
                new TaxReserve.Entry(LocalDate.of(2027, 1, 10), new BigDecimal("1000.50")));

        List<TaxDueDTO> dues = TaxReserve.dues(setting, entries, today, today.plusDays(60));

        // O DAS de novembro venceu em 20/12 e sai da conta.
        assertThat(dues).extracting(TaxDueDTO::competence)
                .containsExactly(YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2027, 2));
        assertThat(dues).extracting(TaxDueDTO::amount).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("150.00"), new BigDecimal("60.03"), BigDecimal.ZERO);
    }

    @Test
    void monthsMarkedAsPaidLeaveTheReserve() {
        var setting = new TaxReserve.Setting(TaxMode.FIXO, new BigDecimal("86.05"), 20, YearMonth.of(2026, 11));

        List<TaxDueDTO> dues = TaxReserve.dues(setting, List.of(), TODAY, TODAY.plusDays(10));

        assertThat(dues).extracting(TaxDueDTO::competence).containsExactly(YearMonth.of(2026, 12));
        assertThat(TaxReserve.reservedOn(dues, TODAY)).isEqualByComparingTo("86.05");
    }
}
