-- Conta do usuario: sessoes que podem ser derrubadas, datas para a tela "Sua conta".
-- session_version vai dentro do token; trocar a senha ou "sair de todos" soma 1 e invalida os tokens antigos.
ALTER TABLE app_user ADD COLUMN session_version integer NOT NULL DEFAULT 0;
ALTER TABLE app_user ADD COLUMN password_changed_at timestamp with time zone;
ALTER TABLE app_user ADD COLUMN last_login_at timestamp with time zone;

-- O mesmo codigo de 6 digitos serve para varias finalidades (um pendente por pessoa por vez).
-- target_email: o endereco novo, na troca de e-mail e na recuperacao feita pelo dono da empresa.
ALTER TABLE email_verification ADD COLUMN purpose varchar(20) NOT NULL DEFAULT 'CONFIRM_EMAIL';
ALTER TABLE email_verification ADD COLUMN target_email varchar(50);
ALTER TABLE email_verification ADD CONSTRAINT ck_email_verification_purpose
    CHECK (purpose IN ('CONFIRM_EMAIL', 'RESET_PASSWORD', 'LOGIN', 'CHANGE_EMAIL', 'OWNER_RECOVERY'));
CREATE INDEX idx_email_verification_target ON email_verification (lower(target_email));

-- Convite para uma empresa por e-mail. Vale para quem ja tem conta e para quem ainda vai se cadastrar.
CREATE TABLE company_invite (
    id bigserial PRIMARY KEY,
    fk_id_company bigint NOT NULL REFERENCES company(id) ON DELETE CASCADE,
    email varchar(50) NOT NULL,
    role varchar(20) NOT NULL,
    fk_id_invited_by bigint REFERENCES app_user(id) ON DELETE SET NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT uk_company_invite UNIQUE (fk_id_company, email),
    CONSTRAINT ck_company_invite_role CHECK (role IN ('OWNER', 'MANAGER', 'VIEWER'))
);
CREATE INDEX idx_company_invite_email ON company_invite (email);

-- Quem sai do sistema deixa de ser membro das empresas (a empresa continua com os outros).
ALTER TABLE user_company DROP CONSTRAINT IF EXISTS user_company_fk_id_user_fkey;
ALTER TABLE user_company ADD CONSTRAINT user_company_fk_id_user_fkey
    FOREIGN KEY (fk_id_user) REFERENCES app_user(id) ON DELETE CASCADE;
