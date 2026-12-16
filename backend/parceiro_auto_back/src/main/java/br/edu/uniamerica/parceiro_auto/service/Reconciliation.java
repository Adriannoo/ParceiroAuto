package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileHintDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileHintDTO.Kind;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Calculo puro da conferencia ao contrario: o dono diz o saldo real e daqui saem as pistas
// do que explica a diferenca. Nada e alterado: o dono decide o que corrigir.
public final class Reconciliation {

    static final int MAX_HINTS = 5;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    public record Tx(Long id, String description, TransactionType type, BigDecimal value, LocalDate date) {}

    public record Rule(String description, TransactionType type, BigDecimal value) {}

    private Reconciliation() {
    }

    // difference = real - sistema. Negativo: o sistema tem dinheiro a mais (falta uma saida ou sobra uma entrada).
    public static List<ReconcileHintDTO> hints(BigDecimal difference, List<Tx> recent, List<Rule> rules) {
        if (difference.signum() == 0) {
            return List.of();
        }
        BigDecimal gap = difference.abs();
        TransactionType missing = difference.signum() < 0 ? TransactionType.SAIDA : TransactionType.ENTRADA;
        TransactionType extra = missing == TransactionType.SAIDA ? TransactionType.ENTRADA : TransactionType.SAIDA;

        List<ReconcileHintDTO> hints = new ArrayList<>();
        rules.stream()
                .filter(rule -> rule.type() == missing && rule.value().compareTo(gap) == 0)
                .forEach(rule -> hints.add(new ReconcileHintDTO(Kind.FALTA_RECORRENCIA, rule.description(),
                        rule.value(), null, null)));

        Set<Long> duplicated = new HashSet<>();
        for (List<Tx> group : duplicates(recent, extra, gap)) {
            group.forEach(tx -> duplicated.add(tx.id()));
            Tx latest = group.stream().max((a, b) -> Long.compare(a.id(), b.id())).orElseThrow();
            hints.add(hint(Kind.DUPLICADO, latest));
        }

        recent.stream()
                .filter(tx -> tx.type() == extra && tx.value().multiply(TWO).compareTo(gap) == 0)
                .forEach(tx -> hints.add(hint(Kind.SINAL_TROCADO, tx)));

        recent.stream()
                .filter(tx -> tx.type() == extra && tx.value().compareTo(gap) == 0 && !duplicated.contains(tx.id()))
                .forEach(tx -> hints.add(hint(Kind.CONFERIR_LANCAMENTO, tx)));

        return hints.stream().limit(MAX_HINTS).toList();
    }

    // Grupos de lancamentos repetidos: mesma descricao, tipo, valor e data.
    private static List<List<Tx>> duplicates(List<Tx> recent, TransactionType type, BigDecimal gap) {
        Map<String, List<Tx>> groups = new LinkedHashMap<>();
        recent.stream()
                .filter(tx -> tx.type() == type && tx.value().compareTo(gap) == 0)
                .forEach(tx -> groups.computeIfAbsent(BrText.normalize(tx.description()) + "|" + tx.date(),
                        key -> new ArrayList<>()).add(tx));
        return groups.values().stream()
                .filter(group -> group.size() > 1)
                .toList();
    }

    private static ReconcileHintDTO hint(Kind kind, Tx tx) {
        return new ReconcileHintDTO(kind, tx.description(), tx.value(), tx.date(), tx.id());
    }
}
