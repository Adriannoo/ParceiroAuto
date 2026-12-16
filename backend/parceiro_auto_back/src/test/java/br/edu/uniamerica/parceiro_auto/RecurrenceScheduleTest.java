package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;
import br.edu.uniamerica.parceiro_auto.service.RecurrenceSchedule;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency.*;
import static org.assertj.core.api.Assertions.assertThat;

class RecurrenceScheduleTest {

    private static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    @Test
    void monthlyOnDay31FallsBackInShortMonthsAndReturnsTo31() {
        // Somar um mes por vez prenderia a regra no dia 28; o calculo parte sempre do inicio.
        assertThat(RecurrenceSchedule.between(d("2027-01-31"), MONTHLY, null, d("2027-01-31"), d("2027-05-31"), 10))
                .containsExactly(d("2027-02-28"), d("2027-03-31"), d("2027-04-30"), d("2027-05-31"));
    }

    @Test
    void leapDayYearlyFallsOnFebruary28AndReturnsOnLeapYears() {
        assertThat(RecurrenceSchedule.between(d("2028-02-29"), YEARLY, null, d("2028-02-29"), d("2032-12-31"), 10))
                .containsExactly(d("2029-02-28"), d("2030-02-28"), d("2031-02-28"), d("2032-02-29"));
    }

    @Test
    void dailyAndWeeklyAdvanceByTheirPeriod() {
        assertThat(RecurrenceSchedule.occurrence(d("2027-01-01"), DAILY, 3)).isEqualTo(d("2027-01-04"));
        assertThat(RecurrenceSchedule.occurrence(d("2027-01-01"), WEEKLY, 2)).isEqualTo(d("2027-01-15"));
    }

    @Test
    void betweenSkipsOccurrenceZeroAndDatesUpToTheCursorAndStopsAtEndDate() {
        assertThat(RecurrenceSchedule.between(d("2027-01-01"), WEEKLY, d("2027-01-29"),
                d("2027-01-10"), d("2027-03-01"), 10))
                .containsExactly(d("2027-01-15"), d("2027-01-22"), d("2027-01-29"));
    }

    @Test
    void betweenRespectsTheLimit() {
        assertThat(RecurrenceSchedule.between(d("2027-01-01"), DAILY, null, d("2027-01-01"), d("2027-12-31"), 3))
                .containsExactly(d("2027-01-02"), d("2027-01-03"), d("2027-01-04"));
    }

    @Test
    void firstOnOrAfterReturnsTodayStartOrNullWhenTheRuleEnded() {
        assertThat(RecurrenceSchedule.firstOnOrAfter(d("2027-01-31"), MONTHLY, null, d("2027-03-01")))
                .isEqualTo(d("2027-03-31"));
        assertThat(RecurrenceSchedule.firstOnOrAfter(d("2027-05-10"), MONTHLY, null, d("2027-03-01")))
                .isEqualTo(d("2027-05-10"));
        assertThat(RecurrenceSchedule.firstOnOrAfter(d("2027-01-10"), MONTHLY, d("2027-02-28"), d("2027-03-01")))
                .isNull();
        assertThat(RecurrenceSchedule.firstOnOrAfter(d("2027-01-10"), RecurrenceFrequency.WEEKLY, d("2027-03-31"),
                d("2027-03-01"))).isEqualTo(d("2027-03-07"));
    }
}
