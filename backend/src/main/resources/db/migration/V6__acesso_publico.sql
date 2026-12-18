-- Link de acompanhamento da OS para o cliente. Guarda só o SHA-256 do token, nunca o token.
CREATE TABLE acesso_publico (
    id               bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id       bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    ordem_servico_id bigint      NOT NULL,
    token_hash       bytea       NOT NULL,
    criado_em        timestamptz NOT NULL DEFAULT now(),
    expira_em        timestamptz NOT NULL,
    revogado_em      timestamptz,
    criado_por       bigint      NOT NULL,

    CONSTRAINT acesso_publico_token_hash_uk    UNIQUE (token_hash),
    CONSTRAINT acesso_publico_ordem_servico_fk FOREIGN KEY (ordem_servico_id, empresa_id)
        REFERENCES ordem_servico (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT acesso_publico_criado_por_fk    FOREIGN KEY (criado_por, empresa_id)
        REFERENCES usuario (id, empresa_id) ON DELETE RESTRICT,

    CONSTRAINT acesso_publico_token_hash_ck    CHECK (length(token_hash) = 32),
    CONSTRAINT acesso_publico_expira_em_ck     CHECK (expira_em > criado_em),
    CONSTRAINT acesso_publico_revogado_em_ck   CHECK (revogado_em IS NULL OR revogado_em >= criado_em)
);

-- No máximo um link não revogado por OS.
CREATE UNIQUE INDEX acesso_publico_ativo_uk ON acesso_publico (ordem_servico_id) WHERE revogado_em IS NULL;
