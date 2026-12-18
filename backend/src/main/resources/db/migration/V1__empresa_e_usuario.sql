-- Empresa: o tenant. Toda tabela de negócio pertence a uma empresa.
CREATE TABLE empresa (
    id                   bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome                 text        NOT NULL,
    -- Zona regional IANA, validada no cadastro e não editável (docs/modelagem.md).
    fuso_horario         text        NOT NULL DEFAULT 'America/Sao_Paulo',
    garantia_padrao_dias integer     NOT NULL DEFAULT 90,
    -- Contador da numeração das OS desta empresa.
    proximo_numero_os    bigint      NOT NULL DEFAULT 1,
    criado_em            timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT empresa_nome_preenchido_ck         CHECK (btrim(nome) <> ''),
    CONSTRAINT empresa_fuso_horario_preenchido_ck CHECK (btrim(fuso_horario) <> ''),
    CONSTRAINT empresa_garantia_padrao_dias_ck    CHECK (garantia_padrao_dias > 0),
    CONSTRAINT empresa_proximo_numero_os_ck       CHECK (proximo_numero_os > 0)
);

CREATE TABLE usuario (
    id                bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id        bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    nome              text        NOT NULL,
    email             text        NOT NULL,
    senha_hash        text        NOT NULL,
    papel             text        NOT NULL,
    ativo             boolean     NOT NULL DEFAULT true,
    deve_trocar_senha boolean     NOT NULL,
    -- Incrementada ao trocar ou redefinir a senha e ao desativar: invalida as sessões anteriores.
    versao_sessao     integer     NOT NULL DEFAULT 0,
    criado_em         timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT usuario_nome_preenchido_ck       CHECK (btrim(nome) <> ''),
    CONSTRAINT usuario_email_preenchido_ck      CHECK (btrim(email) <> ''),
    CONSTRAINT usuario_senha_hash_preenchida_ck CHECK (btrim(senha_hash) <> ''),
    CONSTRAINT usuario_papel_ck                 CHECK (papel IN ('DONO', 'FUNCIONARIO')),
    CONSTRAINT usuario_versao_sessao_ck         CHECK (versao_sessao >= 0),
    -- Alvo das FKs compostas (usuario_id, empresa_id) das tabelas de negócio.
    CONSTRAINT usuario_id_empresa_uk            UNIQUE (id, empresa_id)
);

-- E-mail único no sistema inteiro, sem diferenciar maiúsculas: o login identifica a empresa.
CREATE UNIQUE INDEX usuario_email_uk ON usuario (lower(email));
