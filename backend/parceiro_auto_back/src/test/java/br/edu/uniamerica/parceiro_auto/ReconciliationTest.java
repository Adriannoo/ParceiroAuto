package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileHintDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileHintDTO.Kind;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.service.Reconciliation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.LongStream;

import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.ENTRADA;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.SAIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ReconciliationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);

    @Test
    void balanceThatMatchesHasNoHints() {
        assertThat(Reconciliation.hints(BigDecimal.ZERO, List.of(tx(1, "Gasolina", SAIDA, "120")), List.of())).isEmpty();
    }

    @Test
    void lowerRealBalanceWithTheValueOfARecurringExpenseSuggestsTheMissingOccurrence() {
        var hints = Reconciliation.hints(new BigDecimal("-1800.00"), List.of(),
                List.of(new Reconciliation.Rule("Aluguel", SAIDA, new BigDecimal("1800")),
                        new Reconciliation.Rule("Mensalidade", ENTRADA, new BigDecimal("1800"))));

        assertThat(hints).extracting(ReconcileHintDTO::kind, ReconcileHintDTO::description)
                .containsExactly(tuple(Kind.FALTA_RECORRENCIA, "Aluguel"));
    }

    @Test
    void higherRealBalanceFindsTheDuplicatedExpenseOnlyOnce() {
        var hints = Reconciliation.hints(new BigDecimal("120"), List.of(
                tx(5, "Gasolina", SAIDA, "120"), tx(6, "gasolina", SAIDA, "120"), tx(7, "Gasolina", ENTRADA, "120")),
                List.of());

        assertThat(hints).extracting(ReconcileHintDTO::kind, ReconcileHintDTO::transactionId)
                .containsExactly(tuple(Kind.DUPLICADO, 6L));
    }

    @Test
    void doubleTheValueSuggestsAnEntryRegisteredAsTheWrongType() {
        var hints = Reconciliation.hints(new BigDecimal("-400"), List.of(tx(3, "Venda", ENTRADA, "200")), List.of());

        assertThat(hints).extracting(ReconcileHintDTO::kind).containsExactly(Kind.SINAL_TROCADO);
    }

    @Test
    void sameValueSuggestsCheckingTheTransactionAndHintsAreLimitedToFive() {
        var recent = LongStream.rangeClosed(1, 7)
                .mapToObj(id -> tx(id, "Compra " + id, SAIDA, "50")).toList();

        var hints = Reconciliation.hints(new BigDecimal("50"), recent, List.of());

        assertThat(hints).hasSize(5).allMatch(h -> h.kind() == Kind.CONFERIR_LANCAMENTO && h.date().equals(DAY));
    }

    private static Reconciliation.Tx tx(long id, String description, TransactionType type, String value) {
        return new Reconciliation.Tx(id, description, type, new BigDecimal(value), DAY);
    }
}
