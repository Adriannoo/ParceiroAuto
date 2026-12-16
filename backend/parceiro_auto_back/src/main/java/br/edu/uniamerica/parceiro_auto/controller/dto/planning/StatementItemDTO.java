package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

// Uma linha do extrato. ENCONTRADO: ja existe um lancamento igual (transactionId).
// NOVO: nao existe; categoria e metodo vem sugeridos pelo historico, quando houver.
public record StatementItemDTO(
        LocalDate date,
        String description,
        TransactionType type,
        BigDecimal value,
        Status status,
        Long transactionId,
        Long transactionCategoryId,
        String categoryName,
        TransactionMethod method
) {
    public enum Status { ENCONTRADO, NOVO }
}
