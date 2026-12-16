package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.config.ClockConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

// Dispara a geracao das recorrencias todo dia de madrugada e tambem ao subir a aplicacao,
// para recuperar os dias em que o servidor ficou desligado.
@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.recurrence.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class RecurrenceScheduler {

    private final RecurrenceExecutionService executionService;
    private final Clock clock;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        runDueRules();
    }

    @Scheduled(cron = "${app.recurrence.cron:0 0 2 * * *}", zone = ClockConfig.ZONE)
    public void daily() {
        runDueRules();
    }

    // Devolve o total de movimentacoes criadas; uma regra com erro nao para as demais.
    public int runDueRules() {
        LocalDate today = LocalDate.now(clock);
        int created = 0;
        int failed = 0;
        for (Long ruleId : executionService.findDueRuleIds(today)) {
            try {
                created += executionService.processRule(ruleId, today);
            } catch (RuntimeException e) {
                failed++;
                // A regra fica com o cursor parado e sera tentada de novo na proxima execucao.
                log.warn("Recorrencia id:({}) nao foi gerada: {}", ruleId, e.getMessage());
            }
        }
        log.info("Recorrencias processadas em {}: {} movimentacao(oes) criada(s), {} regra(s) com erro",
                today, created, failed);
        return created;
    }
}
