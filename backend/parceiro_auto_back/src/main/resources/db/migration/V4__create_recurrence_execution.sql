-- Registro de cada ocorrencia ja gerada por uma regra de recorrencia.
-- A chave unica (regra, data) impede lancar o mesmo aluguel duas vezes,
-- mesmo com o job rodando em paralelo ou repetido.
CREATE TABLE recurrence_execution (
    id bigserial PRIMARY KEY,
    fk_id_recurrence_rule bigint NOT NULL REFERENCES recurrence_rule(id) ON DELETE CASCADE,
    occurrence_date date NOT NULL,
    -- Fica nulo se o dono apagar o lancamento gerado: a ocorrencia continua registrada
    -- e por isso nao volta a ser gerada.
    fk_id_transaction bigint REFERENCES transaction(id) ON DELETE SET NULL,
    created_at timestamp NOT NULL,
    CONSTRAINT uk_recurrence_execution_rule_date UNIQUE (fk_id_recurrence_rule, occurrence_date)
);

CREATE INDEX idx_recurrence_execution_transaction ON recurrence_execution (fk_id_transaction);
