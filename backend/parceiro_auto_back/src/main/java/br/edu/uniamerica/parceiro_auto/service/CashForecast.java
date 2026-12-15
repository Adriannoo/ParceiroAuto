package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.AccountForecastDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.DailyBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.ForecastMovementDTO;
import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Calculo puro da previsao de saldo, sem banco e sem relogio.
// Parte do saldo atual da conta e soma as ocorrencias das recorrencias ainda nao lancadas.
// Movimentacoes ja cadastradas com data futura ja estao no saldo atual (o saldo muda no cadastro),
// por isso so as recorrencias entram aqui.
public final class CashForecast {

    // Limite de ocorrencias por regra dentro do horizonte (regra diaria em um ano).
    private static final int MAX_OCCURRENCES = 366;

    public record Account(Long id, String bankName, boolean defaultAccount, BigDecimal balance) {}

    public record Rule(Long accountId, String description, TransactionType type, BigDecimal value,
                       LocalDate startDate, RecurrenceFrequency frequency, LocalDate endDate,
                       LocalDate lastExecution) {}

    private CashForecast() {
    }

    public static List<AccountForecastDTO> project(List<Account> accounts, List<Rule> rules,
                                                   LocalDate today, int days) {
        LocalDate horizon = today.plusDays(days);
        return accounts.stream()
                .map(account -> projectAccount(account, rulesOf(account, rules), today, horizon))
                .toList();
    }

    private static List<Rule> rulesOf(Account account, List<Rule> rules) {
        return rules.stream().filter(rule -> account.id().equals(rule.accountId())).toList();
    }

    private static AccountForecastDTO projectAccount(Account account, List<Rule> rules,
                                                     LocalDate today, LocalDate horizon) {
        List<ForecastMovementDTO> movements = new ArrayList<>();
        for (Rule rule : rules) {
            for (LocalDate date : RecurrenceSchedule.between(rule.startDate(), rule.frequency(), rule.endDate(),
                    rule.lastExecution(), horizon, MAX_OCCURRENCES)) {
                // Ocorrencia vencida e ainda nao gerada pelo job: conta como de hoje.
                LocalDate effective = date.isBefore(today) ? today : date;
                movements.add(new ForecastMovementDTO(effective, rule.description(), rule.type(), rule.value()));
            }
        }
        movements.sort(Comparator.comparing(ForecastMovementDTO::date));

        BigDecimal current = account.balance() == null ? BigDecimal.ZERO : account.balance();
        BigDecimal balance = current;
        BigDecimal lowest = null;
        LocalDate lowestDate = null;
        LocalDate firstNegative = null;
        List<DailyBalanceDTO> daily = new ArrayList<>();
        int next = 0;

        for (LocalDate day = today; !day.isAfter(horizon); day = day.plusDays(1)) {
            while (next < movements.size() && !movements.get(next).date().isAfter(day)) {
                balance = balance.add(signed(movements.get(next)));
                next++;
            }
            daily.add(new DailyBalanceDTO(day, balance));
            if (lowest == null || balance.compareTo(lowest) < 0) {
                lowest = balance;
                lowestDate = day;
            }
            if (firstNegative == null && balance.signum() < 0) {
                firstNegative = day;
            }
        }

        return new AccountForecastDTO(account.id(), account.bankName(), account.defaultAccount(), current,
                lowest, lowestDate, firstNegative, daily, movements);
    }

    private static BigDecimal signed(ForecastMovementDTO movement) {
        return movement.type() == TransactionType.SAIDA ? movement.value().negate() : movement.value();
    }
}
