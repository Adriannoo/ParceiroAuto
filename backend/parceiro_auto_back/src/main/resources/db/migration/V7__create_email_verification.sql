-- Confirmacao do e-mail no cadastro: a conta nova so entra depois de digitar o codigo enviado.
ALTER TABLE app_user ADD COLUMN email_verified boolean NOT NULL DEFAULT false;

-- Contas que ja existiam continuam entrando normalmente.
UPDATE app_user SET email_verified = true WHERE email_verified = false;

-- Um codigo pendente por usuario. Guarda so o hash do codigo, nunca o codigo.
CREATE TABLE email_verification (
    id bigserial PRIMARY KEY,
    fk_id_user bigint NOT NULL UNIQUE REFERENCES app_user(id) ON DELETE CASCADE,
    code_hash varchar(255) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    sent_at timestamp with time zone NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    CONSTRAINT ck_email_verification_attempts CHECK (attempts >= 0)
);
