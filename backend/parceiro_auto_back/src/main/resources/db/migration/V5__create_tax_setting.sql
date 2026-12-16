-- Como a empresa paga o DAS: valor fixo por mes (MEI) ou porcentagem das entradas (Simples).
-- Uma linha por empresa. Serve para separar do saldo o dinheiro que ja e do imposto.
CREATE TABLE tax_setting (
    id bigserial PRIMARY KEY,
    fk_id_company bigint NOT NULL UNIQUE REFERENCES company(id) ON DELETE CASCADE,
    mode varchar(20) NOT NULL,
    -- FIXO: valor em reais. PERCENTUAL: aliquota, ex.: 6.00 = 6%.
    amount DECIMAL(19, 2) NOT NULL,
    due_day integer NOT NULL,
    -- Primeiro dia do ultimo mes de competencia ja pago; nulo se nenhum foi marcado.
    paid_through date,
    CONSTRAINT ck_tax_setting_mode CHECK (mode IN ('FIXO', 'PERCENTUAL')),
    CONSTRAINT ck_tax_setting_amount CHECK (amount >= 0),
    CONSTRAINT ck_tax_setting_due_day CHECK (due_day BETWEEN 1 AND 28)
);
