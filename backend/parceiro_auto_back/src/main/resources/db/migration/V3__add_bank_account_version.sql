-- Controle de concorrencia otimista do saldo (@Version em BankAccount).
-- Contas existentes comecam na versao 0.
ALTER TABLE bank_account ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
