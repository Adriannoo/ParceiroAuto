package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.RecurrenceExecution;
import br.edu.uniamerica.parceiro_auto.entity.RecurrenceRule;
import br.edu.uniamerica.parceiro_auto.entity.Transaction;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceExecutionRepository;
import br.edu.uniamerica.parceiro_auto.repository.RecurrenceRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Transforma as ocorrencias vencidas de uma regra em movimentacoes reais.
// Cada regra roda na propria transacao: se uma falhar, as outras seguem.
@Service
@Slf4j
@RequiredArgsConstructor
public class RecurrenceExecutionService {

    // Teto de ocorrencias geradas por regra em uma execucao (um ano de regra diaria).
    static final int MAX_PER_RULE = 366;

    private final RecurrenceRuleRepository ruleRepository;
    private final RecurrenceExecutionRepository executionRepository;
    private final TransactionService transactionService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<Long> findDueRuleIds(LocalDate today) {
        return ruleRepository.findDueIds(today);
    }

    // Gera as ocorrencias da regra ate "today" e devolve quantas movimentacoes criou.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int processRule(Long ruleId, LocalDate today) {
        RecurrenceRule rule = ruleRepository.findLockedById(ruleId).orElse(null);
        // Outra execucao pode ter processado ou apagado a regra enquanto esperavamos a trava.
        if (rule == null || !rule.getLastExecution().isBefore(today)) {
            return 0;
        }

        List<LocalDate> dates = RecurrenceSchedule.between(rule.getStartDate(), rule.getFrequency(),
                rule.getEndDate(), rule.getLastExecution(), today, MAX_PER_RULE);

        int created = 0;
        for (LocalDate date : dates) {
            // Ja gerada antes (por exemplo, depois de editar a movimentacao original): pula.
            if (!executionRepository.existsByRecurrenceRuleAndOccurrenceDate(rule, date)) {
                record(rule, date, createFromTemplate(rule.getTransaction(), date));
                created++;
            }
        }

        // Bateu no teto: o cursor para na ultima data gerada e o resto sai na proxima execucao.
        boolean reachedLimit = dates.size() == MAX_PER_RULE;
        rule.setLastExecution(reachedLimit ? dates.getLast() : today);

        if (created > 0) {
            log.info("Recorrencia id:({}) gerou {} movimentacao(oes) ate {}", ruleId, created, rule.getLastExecution());
        }
        return created;
    }

    private Transaction createFromTemplate(Transaction template, LocalDate date) {
        // Passa pelo mesmo caminho do cadastro manual: valida, aplica o saldo e respeita o @Version.
        return transactionService.createTransaction(template.getCompany(), template.getBankAccount(),
                template.getTransactionCategory(), template.getType(), template.getDescription(),
                template.getValue(), template.getMethod(), date);
    }

    private void record(RecurrenceRule rule, LocalDate date, Transaction transaction) {
        RecurrenceExecution execution = new RecurrenceExecution();
        execution.setRecurrenceRule(rule);
        execution.setOccurrenceDate(date);
        execution.setGeneratedTransaction(transaction);
        execution.setCreatedAt(LocalDateTime.now(clock));
        executionRepository.save(execution);
    }
}
