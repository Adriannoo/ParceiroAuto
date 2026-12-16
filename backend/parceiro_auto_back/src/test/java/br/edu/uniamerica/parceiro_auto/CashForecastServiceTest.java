package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.*;
import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceExecutionRepository;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceRuleRepository;
import br.edu.uniamerica.parceiro_auto.service.CashForecastService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CashForecastServiceTest {

    private final BankAccountRepository accounts = mock(BankAccountRepository.class);
    private final RecurrenceRuleRepository rules = mock(RecurrenceRuleRepository.class);
    private final RecurrenceExecutionRepository executions = mock(RecurrenceExecutionRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-15T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final CashForecastService service = new CashForecastService(accounts, rules, executions, clock);
    private final Company company = new Company();

    @Test
    void rejectsHorizonOutsideOneToThreeHundredSixtyFiveDays() {
        assertThatThrownBy(() -> service.forecast(company, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.forecast(company, 366)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void projectsEachAccountWithTheRulesOfItsTemplateTransaction() {
        BankAccount account = account();
        RecurrenceRule rule = rule(transaction(account, "Aluguel", "800.00"));
        when(accounts.findByCompany(company)).thenReturn(List.of(account));
        when(rules.findByTransactionCompany(company)).thenReturn(List.of(rule));

        var forecast = service.forecast(company, 30).getFirst();

        assertThat(forecast.bankAccountId()).isEqualTo(5L);
        assertThat(forecast.bankName()).isEqualTo("Sicoob");
        assertThat(forecast.defaultAccount()).isTrue();
        assertThat(forecast.firstNegativeDate()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(forecast.movements()).singleElement().extracting(movement -> movement.description())
                .isEqualTo("Aluguel");
    }

    @Test
    void mapsRecentlyGeneratedTransactions() {
        BankAccount account = account();
        Transaction generated = transaction(account, "Aluguel", "800.00");
        generated.setId(42L);
        generated.setDate(LocalDate.of(2026, 12, 5));
        RecurrenceExecution execution = new RecurrenceExecution();
        execution.setRecurrenceRule(rule(transaction(account, "Aluguel", "800.00")));
        execution.setGeneratedTransaction(generated);
        when(executions.findGeneratedByCompanySince(eq(company), eq(LocalDate.of(2026, 12, 8)), any(Pageable.class)))
                .thenReturn(List.of(execution));

        var result = service.recentGenerated(company, 7, 5);

        assertThat(result).singleElement().satisfies(item -> {
            assertThat(item.transactionId()).isEqualTo(42L);
            assertThat(item.date()).isEqualTo(LocalDate.of(2026, 12, 5));
            assertThat(item.frequency()).isEqualTo(RecurrenceFrequency.MONTHLY);
            assertThat(item.type()).isEqualTo(TransactionType.SAIDA);
        });
    }

    private BankAccount account() {
        BankAccount account = new BankAccount();
        account.setId(5L);
        account.setBankName("Sicoob");
        account.setDefaultAccount(true);
        account.setBalance(new BigDecimal("500.00"));
        return account;
    }

    private Transaction transaction(BankAccount account, String description, String value) {
        Transaction transaction = new Transaction();
        transaction.setBankAccount(account);
        transaction.setDescription(description);
        transaction.setType(TransactionType.SAIDA);
        transaction.setValue(new BigDecimal(value));
        return transaction;
    }

    private RecurrenceRule rule(Transaction template) {
        RecurrenceRule rule = new RecurrenceRule();
        rule.setTransaction(template);
        rule.setFrequency(RecurrenceFrequency.MONTHLY);
        rule.setStartDate(LocalDate.of(2026, 12, 5));
        rule.setLastExecution(LocalDate.of(2026, 12, 5));
        return rule;
    }
}
