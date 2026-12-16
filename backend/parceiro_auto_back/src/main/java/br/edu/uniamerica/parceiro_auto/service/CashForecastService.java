package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.AccountForecastDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.GeneratedTransactionDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.RecurrenceExecution;
import br.edu.uniamerica.parceiro_auto.entity.Transaction;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceExecutionRepository;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

// Le contas e regras da empresa e entrega a previsao de saldo e os lancamentos automaticos recentes.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CashForecastService {

    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 365;

    private final BankAccountRepository bankAccountRepository;
    private final RecurrenceRuleRepository recurrenceRuleRepository;
    private final RecurrenceExecutionRepository executionRepository;
    private final Clock clock;

    public List<AccountForecastDTO> forecast(Company company, int days) {
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new IllegalArgumentException("O horizonte da previsao deve ficar entre 1 e 365 dias");
        }
        var accounts = bankAccountRepository.findByCompany(company).stream()
                .map(account -> new CashForecast.Account(account.getId(), account.getBankName(),
                        account.isDefaultAccount(), account.getBalance()))
                .toList();
        var rules = recurrenceRuleRepository.findByTransactionCompany(company).stream()
                .map(rule -> {
                    Transaction template = rule.getTransaction();
                    return new CashForecast.Rule(template.getBankAccount().getId(), template.getDescription(),
                            template.getType(), template.getValue(), rule.getStartDate(), rule.getFrequency(),
                            rule.getEndDate(), rule.getLastExecution());
                })
                .toList();
        return CashForecast.project(accounts, rules, LocalDate.now(clock), days);
    }

    public List<GeneratedTransactionDTO> recentGenerated(Company company, int days, int limit) {
        LocalDate since = LocalDate.now(clock).minusDays(days);
        return executionRepository.findGeneratedByCompanySince(company, since, PageRequest.of(0, limit)).stream()
                .map(CashForecastService::toGeneratedDTO)
                .toList();
    }

    private static GeneratedTransactionDTO toGeneratedDTO(RecurrenceExecution execution) {
        Transaction transaction = execution.getGeneratedTransaction();
        return new GeneratedTransactionDTO(transaction.getId(), transaction.getDescription(), transaction.getType(),
                transaction.getValue(), transaction.getDate(), execution.getRecurrenceRule().getFrequency());
    }
}
