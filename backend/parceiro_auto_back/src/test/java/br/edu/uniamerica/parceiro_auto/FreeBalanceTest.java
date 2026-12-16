package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.DailyBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendAnswerDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxDueDTO;
import br.edu.uniamerica.parceiro_auto.service.FreeBalance;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FreeBalanceTest {

    private static final LocalDate D0 = LocalDate.of(2026, 12, 30);
    private static final LocalDate D1 = D0.plusDays(1);
    private static final LocalDate D2 = D0.plusDays(2);

    private final List<DailyBalanceDTO> free = List.of(day(D0, "1000"), day(D1, "500"), day(D2, "800"));

    @Test
    void sumsAccountsDayByDayAndSubtractsTheTaxOfMonthsAlreadyStarted() {
        var total = FreeBalance.total(List.of(
                List.of(day(D0, "100"), day(D1, "200"), day(D2, "300")),
                List.of(day(D0, "10"), day(D1, "20"), day(D2, "30"))));
        var dues = List.of(new TaxDueDTO(YearMonth.of(2026, 12), LocalDate.of(2027, 1, 20), new BigDecimal("50")),
                new TaxDueDTO(YearMonth.of(2027, 1), LocalDate.of(2027, 2, 20), new BigDecimal("40")));

        var curve = FreeBalance.curve(total, dues);

        assertThat(curve).extracting(DailyBalanceDTO::balance).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("60"), new BigDecimal("170"), new BigDecimal("240"));
    }

    @Test
    void spendingThatKeepsTheBalanceAboveZeroFits() {
        SpendAnswerDTO answer = FreeBalance.check(free, D0, new BigDecimal("400"));

        assertThat(answer.fits()).isTrue();
        assertThat(answer.lowestBalance()).isEqualByComparingTo("100");
        assertThat(answer.lowestDate()).isEqualTo(D1);
        assertThat(answer.firstNegativeDate()).isNull();
        assertThat(answer.earliestFitDate()).isEqualTo(D0);
    }

    @Test
    void spendingThatTurnsRedSaysTheFirstDayItWouldFit() {
        SpendAnswerDTO answer = FreeBalance.check(free, D0, new BigDecimal("600"));

        assertThat(answer.fits()).isFalse();
        assertThat(answer.firstNegativeDate()).isEqualTo(D1);
        assertThat(answer.lowestBalance()).isEqualByComparingTo("-100");
        assertThat(answer.earliestFitDate()).isEqualTo(D2);
    }

    @Test
    void spendingBiggerThanAnyFutureBalanceNeverFits() {
        assertThat(FreeBalance.check(free, D0, new BigDecimal("900")).earliestFitDate()).isNull();
    }

    @Test
    void daysBeforeTheSpendingKeepTheirBalance() {
        SpendAnswerDTO answer = FreeBalance.check(free, D1, new BigDecimal("100"));

        assertThat(answer.fits()).isTrue();
        assertThat(answer.lowestBalance()).isEqualByComparingTo("400");
        assertThat(answer.lowestDate()).isEqualTo(D1);
    }

    private static DailyBalanceDTO day(LocalDate date, String value) {
        return new DailyBalanceDTO(date, new BigDecimal(value));
    }
}
