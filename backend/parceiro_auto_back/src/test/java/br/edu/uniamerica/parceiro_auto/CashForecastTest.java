package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.AccountForecastDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.DailyBalanceDTO;
import br.edu.uniamerica.parceiro_auto.service.CashForecast;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency.MONTHLY;
import static br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency.WEEKLY;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.ENTRADA;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.SAIDA;
import static org.assertj.core.api.Assertions.assertThat;

class CashForecastTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private static BigDecimal brl(String value) {
        return new BigDecimal(value);
    }

    private static BigDecimal balanceOn(AccountForecastDTO forecast, String iso) {
        return forecast.days().stream().filter(day -> day.date().equals(LocalDate.parse(iso)))
                .map(DailyBalanceDTO::balance).findFirst().orElseThrow();
    }

    @Test
    void findsTheFirstNegativeDayWhenRentAndTaxesFallBeforeTheIncome() {
        var account = new CashForecast.Account(1L, "Sicoob", true, brl("4860.00"));
        var rent = new CashForecast.Rule(1L, "Aluguel", SAIDA, brl("3800.00"),
                LocalDate.of(2026, 12, 5), MONTHLY, null, LocalDate.of(2026, 12, 5));
        var tax = new CashForecast.Rule(1L, "Simples Nacional", SAIDA, brl("2300.00"),
                LocalDate.of(2026, 12, 5), MONTHLY, null, LocalDate.of(2026, 12, 5));
        var ifood = new CashForecast.Rule(1L, "Repasse iFood", ENTRADA, brl("1000.00"),
                LocalDate.of(2026, 12, 7), MONTHLY, null, LocalDate.of(2026, 12, 7));

        var forecast = CashForecast.project(List.of(account), List.of(rent, tax, ifood), TODAY, 90).getFirst();

        assertThat(forecast.days()).hasSize(91);
        assertThat(forecast.currentBalance()).isEqualByComparingTo("4860.00");
        assertThat(balanceOn(forecast, "2027-01-04")).isEqualByComparingTo("4860.00");
        assertThat(forecast.firstNegativeDate()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(balanceOn(forecast, "2027-01-05")).isEqualByComparingTo("-1240.00");
        assertThat(balanceOn(forecast, "2027-01-07")).isEqualByComparingTo("-240.00");
        assertThat(forecast.lowestBalance()).isEqualByComparingTo("-11440.00");
        assertThat(forecast.lowestBalanceDate()).isEqualTo(LocalDate.of(2027, 3, 5));
        assertThat(forecast.movements()).hasSize(9);
    }

    @Test
    void pendingOccurrenceNotYetGeneratedCountsToday() {
        // Cursor parado em 01/12: a ocorrencia de 08/12 ainda nao virou lancamento.
        var account = new CashForecast.Account(2L, "Caixa", false, null);
        var weekly = new CashForecast.Rule(2L, "Diarista", SAIDA, brl("150.00"),
                LocalDate.of(2026, 12, 1), WEEKLY, LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 1));

        var forecast = CashForecast.project(List.of(account), List.of(weekly), TODAY, 3).getFirst();

        assertThat(forecast.currentBalance()).isEqualByComparingTo("0");
        assertThat(forecast.days().getFirst().balance()).isEqualByComparingTo("-300.00");
        assertThat(forecast.firstNegativeDate()).isEqualTo(TODAY);
        assertThat(forecast.movements()).extracting(movement -> movement.date()).containsOnly(TODAY);
    }

    @Test
    void accountWithoutRulesKeepsItsBalanceAndIgnoresOtherAccountsRules() {
        var main = new CashForecast.Account(1L, "Sicoob", true, brl("500.00"));
        var other = new CashForecast.Account(2L, "Caixa", false, brl("10.00"));
        var rule = new CashForecast.Rule(2L, "Tarifa", SAIDA, brl("20.00"),
                LocalDate.of(2026, 12, 1), MONTHLY, null, LocalDate.of(2026, 12, 1));

        var forecasts = CashForecast.project(List.of(main, other), List.of(rule), TODAY, 30);

        assertThat(forecasts.getFirst().firstNegativeDate()).isNull();
        assertThat(forecasts.getFirst().lowestBalance()).isEqualByComparingTo("500.00");
        assertThat(forecasts.getFirst().lowestBalanceDate()).isEqualTo(TODAY);
        assertThat(forecasts.getFirst().movements()).isEmpty();
        assertThat(forecasts.get(1).firstNegativeDate()).isEqualTo(LocalDate.of(2027, 1, 1));
    }
}
