-- Teto de envios do codigo por hora e idade da conta pendente.
-- sends/window_started_at: quantos codigos sairam na janela de 1 hora atual (o reenvio nao zera).
-- created_at: quando o cadastro pendente comecou; depois de 24 h outro cadastro pode assumir o e-mail.
ALTER TABLE email_verification ADD COLUMN created_at timestamp with time zone NOT NULL DEFAULT now();
ALTER TABLE email_verification ADD COLUMN window_started_at timestamp with time zone NOT NULL DEFAULT now();
ALTER TABLE email_verification ADD COLUMN sends integer NOT NULL DEFAULT 1;
ALTER TABLE email_verification ADD CONSTRAINT ck_email_verification_sends CHECK (sends >= 0);

-- Login sempre em minusculas. Contas antigas com maiusculas sao convertidas,
-- exceto se a conversao colidir com outra conta (essas ficam como estao).
UPDATE app_user u SET login = lower(u.login)
WHERE u.login <> lower(u.login)
  AND (SELECT count(*) FROM app_user o WHERE lower(o.login) = lower(u.login)) = 1;
