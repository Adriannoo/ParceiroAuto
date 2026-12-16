package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// Rascunho montado a partir de uma frase. Nada e salvo: o dono confere e envia para /api/transactions.
// missing lista o que nao deu para descobrir (valor, descricao, categoria, conta).
public record QuickEntryDraftDTO(
        String description,
        BigDecimal value,
        LocalDate date,
        TransactionType type,
        TransactionMethod method,
        Long bankAccountId,
        String bankName,
        Long transactionCategoryId,
        String categoryName,
        List<String> missing
) {}
