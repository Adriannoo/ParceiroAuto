-- Tipos de negocio e as categorias que cada um ganha ao cadastrar a empresa.
-- Ficam no banco para que um tipo novo (ou uma categoria a mais) seja so uma linha, sem mudar codigo.
CREATE TABLE business_type (
    id bigserial PRIMARY KEY,
    code varchar(30) NOT NULL UNIQUE,
    name varchar(60) NOT NULL,
    description varchar(160) NOT NULL,
    position integer NOT NULL,
    active boolean NOT NULL DEFAULT true
);

CREATE TABLE business_type_category (
    id bigserial PRIMARY KEY,
    fk_id_business_type bigint NOT NULL REFERENCES business_type(id) ON DELETE CASCADE,
    name varchar(50) NOT NULL,
    type varchar(50) NOT NULL,
    position integer NOT NULL,
    CONSTRAINT ck_business_type_category_type CHECK (type IN ('ENTRADA', 'SAIDA')),
    CONSTRAINT uk_business_type_category_name UNIQUE (fk_id_business_type, name)
);

-- Tipo escolhido no cadastro. Empresas antigas ficam sem tipo: as categorias delas nao mudam.
ALTER TABLE company ADD COLUMN fk_id_business_type bigint REFERENCES business_type(id);

INSERT INTO business_type (code, name, description, position) VALUES
    ('GERAL', 'Geral', 'Para qualquer negócio: categorias básicas para começar e ajustar depois.', 1),
    ('COMERCIO', 'Comércio e loja', 'Revenda de produtos no balcão ou pela internet.', 2),
    ('ALIMENTACAO', 'Restaurante e alimentação', 'Restaurante, lanchonete, padaria, marmitas e delivery.', 3),
    ('SERVICOS', 'Prestação de serviços', 'Consultoria, agência, técnico, autônomo com contratos ou avulsos.', 4),
    ('ARTESANATO', 'Artesanato e produção própria', 'Produtos feitos à mão, vendidos em feiras, encomendas e online.', 5),
    ('OFICINA', 'Oficina e autopeças', 'Mecânica, funilaria, elétrica e venda de peças.', 6),
    ('BELEZA', 'Beleza e estética', 'Salão, barbearia, manicure, estética e venda de produtos.', 7),
    ('CONSTRUCAO', 'Construção e reformas', 'Obras, empreitadas, reformas e serviços de manutenção predial.', 8);

INSERT INTO business_type_category (fk_id_business_type, name, type, position)
SELECT t.id, c.name, c.type, c.position
FROM business_type t
JOIN (VALUES
    ('GERAL', 'Vendas', 'ENTRADA', 1),
    ('GERAL', 'Serviços prestados', 'ENTRADA', 2),
    ('GERAL', 'Outras entradas', 'ENTRADA', 3),
    ('GERAL', 'Fornecedores', 'SAIDA', 4),
    ('GERAL', 'Salários e pró-labore', 'SAIDA', 5),
    ('GERAL', 'Impostos', 'SAIDA', 6),
    ('GERAL', 'Aluguel', 'SAIDA', 7),
    ('GERAL', 'Energia e água', 'SAIDA', 8),
    ('GERAL', 'Internet e telefone', 'SAIDA', 9),
    ('GERAL', 'Tarifas bancárias', 'SAIDA', 10),
    ('GERAL', 'Outras saídas', 'SAIDA', 11),

    ('COMERCIO', 'Vendas no balcão', 'ENTRADA', 1),
    ('COMERCIO', 'Vendas online', 'ENTRADA', 2),
    ('COMERCIO', 'Outras entradas', 'ENTRADA', 3),
    ('COMERCIO', 'Compra de mercadorias', 'SAIDA', 4),
    ('COMERCIO', 'Frete', 'SAIDA', 5),
    ('COMERCIO', 'Embalagens', 'SAIDA', 6),
    ('COMERCIO', 'Taxas de cartão', 'SAIDA', 7),
    ('COMERCIO', 'Salários e pró-labore', 'SAIDA', 8),
    ('COMERCIO', 'Impostos', 'SAIDA', 9),
    ('COMERCIO', 'Aluguel', 'SAIDA', 10),
    ('COMERCIO', 'Energia e água', 'SAIDA', 11),
    ('COMERCIO', 'Marketing', 'SAIDA', 12),

    ('ALIMENTACAO', 'Vendas no salão', 'ENTRADA', 1),
    ('ALIMENTACAO', 'Delivery', 'ENTRADA', 2),
    ('ALIMENTACAO', 'Eventos e encomendas', 'ENTRADA', 3),
    ('ALIMENTACAO', 'Insumos e alimentos', 'SAIDA', 4),
    ('ALIMENTACAO', 'Bebidas', 'SAIDA', 5),
    ('ALIMENTACAO', 'Gás', 'SAIDA', 6),
    ('ALIMENTACAO', 'Embalagens', 'SAIDA', 7),
    ('ALIMENTACAO', 'Taxas de aplicativo de entrega', 'SAIDA', 8),
    ('ALIMENTACAO', 'Salários e pró-labore', 'SAIDA', 9),
    ('ALIMENTACAO', 'Impostos', 'SAIDA', 10),
    ('ALIMENTACAO', 'Aluguel', 'SAIDA', 11),
    ('ALIMENTACAO', 'Energia e água', 'SAIDA', 12),

    ('SERVICOS', 'Serviços prestados', 'ENTRADA', 1),
    ('SERVICOS', 'Contratos mensais', 'ENTRADA', 2),
    ('SERVICOS', 'Consultorias', 'ENTRADA', 3),
    ('SERVICOS', 'Ferramentas e softwares', 'SAIDA', 4),
    ('SERVICOS', 'Deslocamento', 'SAIDA', 5),
    ('SERVICOS', 'Salários e pró-labore', 'SAIDA', 6),
    ('SERVICOS', 'Impostos', 'SAIDA', 7),
    ('SERVICOS', 'Aluguel', 'SAIDA', 8),
    ('SERVICOS', 'Internet e telefone', 'SAIDA', 9),
    ('SERVICOS', 'Marketing', 'SAIDA', 10),

    ('ARTESANATO', 'Vendas em feiras', 'ENTRADA', 1),
    ('ARTESANATO', 'Encomendas', 'ENTRADA', 2),
    ('ARTESANATO', 'Vendas online', 'ENTRADA', 3),
    ('ARTESANATO', 'Matéria-prima', 'SAIDA', 4),
    ('ARTESANATO', 'Ferramentas', 'SAIDA', 5),
    ('ARTESANATO', 'Embalagens', 'SAIDA', 6),
    ('ARTESANATO', 'Taxas de feiras e eventos', 'SAIDA', 7),
    ('ARTESANATO', 'Frete', 'SAIDA', 8),
    ('ARTESANATO', 'Taxas de cartão', 'SAIDA', 9),
    ('ARTESANATO', 'Impostos', 'SAIDA', 10),

    ('OFICINA', 'Mão de obra', 'ENTRADA', 1),
    ('OFICINA', 'Venda de peças', 'ENTRADA', 2),
    ('OFICINA', 'Revisões', 'ENTRADA', 3),
    ('OFICINA', 'Compra de peças', 'SAIDA', 4),
    ('OFICINA', 'Ferramentas e equipamentos', 'SAIDA', 5),
    ('OFICINA', 'Descarte de resíduos', 'SAIDA', 6),
    ('OFICINA', 'Salários e pró-labore', 'SAIDA', 7),
    ('OFICINA', 'Impostos', 'SAIDA', 8),
    ('OFICINA', 'Aluguel', 'SAIDA', 9),
    ('OFICINA', 'Energia e água', 'SAIDA', 10),

    ('BELEZA', 'Atendimentos', 'ENTRADA', 1),
    ('BELEZA', 'Venda de produtos', 'ENTRADA', 2),
    ('BELEZA', 'Pacotes', 'ENTRADA', 3),
    ('BELEZA', 'Produtos e cosméticos', 'SAIDA', 4),
    ('BELEZA', 'Comissões', 'SAIDA', 5),
    ('BELEZA', 'Aluguel', 'SAIDA', 6),
    ('BELEZA', 'Energia e água', 'SAIDA', 7),
    ('BELEZA', 'Impostos', 'SAIDA', 8),
    ('BELEZA', 'Marketing', 'SAIDA', 9),

    ('CONSTRUCAO', 'Obras e empreitadas', 'ENTRADA', 1),
    ('CONSTRUCAO', 'Serviços avulsos', 'ENTRADA', 2),
    ('CONSTRUCAO', 'Medições', 'ENTRADA', 3),
    ('CONSTRUCAO', 'Material de construção', 'SAIDA', 4),
    ('CONSTRUCAO', 'Mão de obra terceirizada', 'SAIDA', 5),
    ('CONSTRUCAO', 'Aluguel de equipamentos', 'SAIDA', 6),
    ('CONSTRUCAO', 'Combustível', 'SAIDA', 7),
    ('CONSTRUCAO', 'Salários e pró-labore', 'SAIDA', 8),
    ('CONSTRUCAO', 'Impostos', 'SAIDA', 9)
) AS c(code, name, type, position) ON c.code = t.code;

-- Acentos nas categorias padrao antigas, criadas pelo sistema sem acento.
-- So renomeia quando a empresa ainda nao tem a versao acentuada (o nome e unico por empresa).
UPDATE transaction_category tc SET name = fix.correct
FROM (VALUES ('Servicos', 'Serviços'), ('Pecas', 'Peças'), ('Salarios', 'Salários'), ('Manutencao', 'Manutenção'))
    AS fix(wrong, correct)
WHERE tc.name = fix.wrong
  AND NOT EXISTS (
      SELECT 1 FROM transaction_category other
      WHERE other.fk_id_company = tc.fk_id_company AND other.name = fix.correct
  );
