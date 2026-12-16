package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import java.math.BigDecimal;
import java.time.LocalDate;

// Uma pista do que explica a diferenca. transactionId e date sao nulos quando a pista e uma recorrencia.
public record ReconcileHintDTO(
        Kind kind,
        String description,
        BigDecimal value,
        LocalDate date,
        Long transactionId
) {
    public enum Kind {
        // Uma recorrencia com o valor exato da diferenca nao foi lancada.
        FALTA_RECORRENCIA,
        // O mesmo lancamento aparece duas vezes.
        DUPLICADO,
        // Um lancamento entrou como saida em vez de entrada, ou o contrario (diferenca = 2x o valor).
        SINAL_TROCADO,
        // Um lancamento com o valor da diferenca talvez nao tenha acontecido no banco.
        CONFERIR_LANCAMENTO
    }
}
