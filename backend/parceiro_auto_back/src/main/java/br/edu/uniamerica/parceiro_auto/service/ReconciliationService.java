package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileResultDTO;
import br.edu.uniamerica.parceiro_auto.entity.BankAccount;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.Transaction;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceRuleRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

// Compara o saldo real informado com o do sistema e procura pistas nos ultimos 90 dias.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReconciliationService {

    static final int LOOKBACK_DAYS = 90;

    private final AccountLookup accountLookup;
    private final TransactionRepository transactionRepository;
    private final RecurrenceRuleRepository recurrenceRuleRepository;
    private final Clock clock;

    public ReconcileResultDTO reconcile(Company company, Long accountId, BigDecimal realBalance) {
        BankAccount account = accountLookup.require(company, accountId);
        BigDecimal system = account.getBalance();
        BigDecimal difference = realBalance.subtract(system);

        LocalDate since = LocalDate.now(clock).minusDays(LOOKBACK_DAYS);
        var recent = transactionRepository.findByBankAccountOrderByDateDescIdDesc(account).stream()
                .filter(t -> !t.getDate().isBefore(since))
                .map(ReconciliationService::toTx)
                .toList();
        var rules = recurrenceRuleRepository.findByTransactionCompany(company).stream()
                .map(rule -> rule.getTransaction())
                .filter(template -> template.getBankAccount().getId().equals(account.getId()))
                .map(template -> new Reconciliation.Rule(template.getDescription(), template.getType(),
                        template.getValue()))
                .toList();

        return new ReconcileResultDTO(account.getId(), system, realBalance, difference,
                Reconciliation.hints(difference, recent, rules));
    }

    private static Reconciliation.Tx toTx(Transaction t) {
        return new Reconciliation.Tx(t.getId(), t.getDescription(), t.getType(), t.getValue(), t.getDate());
    }
}
