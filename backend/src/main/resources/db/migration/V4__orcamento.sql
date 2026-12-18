-- Cada revisão é uma nova versão; as anteriores ficam como histórico.
CREATE TABLE orcamento (
    id                     bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id             bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    ordem_servico_id       bigint      NOT NULL,
    numero_versao          integer     NOT NULL,
    status                 text        NOT NULL,
    observacao             text,
    enviado_em             timestamptz,
    decidido_em            timestamptz,
    canal_decisao          text,
    -- Nulo quando a decisão veio do link público.
    decisao_registrada_por bigint,
    motivo_recusa          text,
    -- A versão deixou de ser a vigente quando outra foi enviada.
    substituido_em         timestamptz,
    criado_por             bigint      NOT NULL,
    criado_em              timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT orcamento_versao_uk         UNIQUE (ordem_servico_id, numero_versao),
    CONSTRAINT orcamento_id_empresa_uk     UNIQUE (id, empresa_id),
    CONSTRAINT orcamento_ordem_servico_fk  FOREIGN KEY (ordem_servico_id, empresa_id)
        REFERENCES ordem_servico (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT orcamento_decisao_por_fk    FOREIGN KEY (decisao_registrada_por, empresa_id)
        REFERENCES usuario (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT orcamento_criado_por_fk     FOREIGN KEY (criado_por, empresa_id)
        REFERENCES usuario (id, empresa_id) ON DELETE RESTRICT,

    CONSTRAINT orcamento_numero_versao_ck  CHECK (numero_versao > 0),
    CONSTRAINT orcamento_status_ck         CHECK (status IN ('RASCUNHO', 'ENVIADO', 'APROVADO', 'RECUSADO')),
    CONSTRAINT orcamento_canal_valor_ck    CHECK (canal_decisao IS NULL
        OR canal_decisao IN ('BALCAO', 'TELEFONE', 'MENSAGEM', 'LINK_PUBLICO')),
    CONSTRAINT orcamento_observacao_preenchida_ck CHECK (observacao IS NULL OR btrim(observacao) <> ''),
    CONSTRAINT orcamento_motivo_preenchido_ck CHECK (motivo_recusa IS NULL OR btrim(motivo_recusa) <> ''),

    -- Invariantes de cada status (docs/modelagem.md, seção 3).
    CONSTRAINT orcamento_enviado_em_ck     CHECK ((enviado_em IS NULL) = (status = 'RASCUNHO')),
    CONSTRAINT orcamento_decidido_em_ck    CHECK ((decidido_em IS NULL) = (status IN ('RASCUNHO', 'ENVIADO'))),
    CONSTRAINT orcamento_canal_ck          CHECK ((canal_decisao IS NULL) = (decidido_em IS NULL)),
    CONSTRAINT orcamento_decisao_por_ck    CHECK ((decisao_registrada_por IS NULL)
        = (decidido_em IS NULL OR canal_decisao IS NOT DISTINCT FROM 'LINK_PUBLICO')),
    CONSTRAINT orcamento_motivo_recusa_ck  CHECK (motivo_recusa IS NULL OR status = 'RECUSADO'),
    CONSTRAINT orcamento_substituido_ck    CHECK (substituido_em IS NULL OR status IN ('APROVADO', 'RECUSADO'))
);

-- No máximo um orçamento em aberto (rascunho ou enviado) por OS.
CREATE UNIQUE INDEX orcamento_em_aberto_uk ON orcamento (ordem_servico_id)
    WHERE status IN ('RASCUNHO', 'ENVIADO');

-- No máximo um orçamento aprovado vigente por OS.
CREATE UNIQUE INDEX orcamento_aprovado_vigente_uk ON orcamento (ordem_servico_id)
    WHERE status = 'APROVADO' AND substituido_em IS NULL;

-- Descritivos: não se ligam ao estoque. O total do orçamento é a soma dos itens.
CREATE TABLE orcamento_item (
    id             bigint        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id     bigint        NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    orcamento_id   bigint        NOT NULL,
    tipo           text          NOT NULL,
    descricao      text          NOT NULL,
    quantidade     integer       NOT NULL,
    valor_unitario numeric(12, 2) NOT NULL,

    CONSTRAINT orcamento_item_orcamento_fk FOREIGN KEY (orcamento_id, empresa_id)
        REFERENCES orcamento (id, empresa_id) ON DELETE RESTRICT,

    CONSTRAINT orcamento_item_tipo_ck       CHECK (tipo IN ('SERVICO', 'PECA')),
    CONSTRAINT orcamento_item_descricao_ck  CHECK (btrim(descricao) <> ''),
    CONSTRAINT orcamento_item_quantidade_ck CHECK (quantidade > 0),
    CONSTRAINT orcamento_item_valor_ck      CHECK (valor_unitario >= 0)
);

CREATE INDEX orcamento_item_orcamento_idx ON orcamento_item (orcamento_id);
