package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.RecurrenceExecutionService;
import br.edu.uniamerica.parceiro_auto.service.RecurrenceScheduler;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RecurrenceSchedulerTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 3, 10);
    private final RecurrenceExecutionService service = mock(RecurrenceExecutionService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2027-03-10T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final RecurrenceScheduler scheduler = new RecurrenceScheduler(service, clock);

    @Test
    void sumsCreatedTransactionsAndKeepsGoingWhenOneRuleFails() {
        when(service.findDueRuleIds(TODAY)).thenReturn(List.of(1L, 2L, 3L));
        when(service.processRule(1L, TODAY)).thenReturn(2);
        when(service.processRule(2L, TODAY)).thenThrow(new IllegalArgumentException("A categoria selecionada está inativa"));
        when(service.processRule(3L, TODAY)).thenReturn(1);

        assertThat(scheduler.runDueRules()).isEqualTo(3);
        verify(service).processRule(3L, TODAY);
    }

    @Test
    void startupAndDailyTriggersRunTheSameRoutine() {
        when(service.findDueRuleIds(TODAY)).thenReturn(List.of());

        scheduler.onStartup();
        scheduler.daily();

        verify(service, times(2)).findDueRuleIds(TODAY);
        verify(service, never()).processRule(anyLong(), any());
    }
}
