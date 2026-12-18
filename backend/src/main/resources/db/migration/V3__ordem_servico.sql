CREATE TABLE ordem_servico (
    id                bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id        bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    -- Sequencial por empresa, tirado de empresa.proximo_numero_os.
    numero            bigint      NOT NULL,
    equipamento_id    bigint      NOT NULL,
    status            text        NOT NULL,
    resultado         text,
    -- Retrato da entrada do aparelho: não muda depois da criação.
    defeito_relatado  text        NOT NULL,
    estado_entrada    text        NOT NULL,
    acessorios        text,
    diagnostico       text,
    previsao_entrega  date,
    os_garantia_de_id bigint,
    -- Gravados uma única vez, na entrega.
    garantia_dias     integer,
    garantia_ate      date,
    entregue_em       timestamptz,
    criado_por        bigint      NOT NULL,
    criado_em         timestamptz NOT NULL DEFAULT now(),
    atualizado_em     timestamptz NOT NULL DEFAULT now(),
    -- Lock otimista: a tela envia a versão que mostrou.
    versao            integer     NOT NULL DEFAULT 0,

    CONSTRAINT ordem_servico_numero_uk          UNIQUE (empresa_id, numero),
    CONSTRAINT ordem_servico_id_empresa_uk      UNIQUE (id, empresa_id),
    CONSTRAINT ordem_servico_equipamento_fk     FOREIGN KEY (equipamento_id, empresa_id)
        REFERENCES equipamento (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT ordem_servico_garantia_de_fk     FOREIGN KEY (os_garantia_de_id, empresa_id)
        REFERENCES ordem_servico (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT ordem_servico_criado_por_fk      FOREIGN KEY (criado_por, empresa_id)
        REFERENCES usuario (id, empresa_id) ON DELETE RESTRICT,

    CONSTRAINT ordem_servico_numero_ck          CHECK (numero > 0),
    CONSTRAINT ordem_servico_versao_ck          CHECK (versao >= 0),
    CONSTRAINT ordem_servico_status_ck          CHECK (status IN ('RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO',
        'EM_REPARO', 'AGUARDANDO_RETIRADA', 'ENTREGUE', 'CANCELADA')),
    CONSTRAINT ordem_servico_resultado_valor_ck CHECK (resultado IS NULL OR resultado IN ('REPARADO', 'RECUSADO', 'SEM_CONSERTO')),
    CONSTRAINT ordem_servico_defeito_preenchido_ck CHECK (btrim(defeito_relatado) <> ''),
    CONSTRAINT ordem_servico_estado_entrada_preenchido_ck CHECK (btrim(estado_entrada) <> ''),
    CONSTRAINT ordem_servico_acessorios_preenchido_ck CHECK (acessorios IS NULL OR btrim(acessorios) <> ''),

    -- Invariantes de cada estado (docs/modelagem.md, seção 3).
    CONSTRAINT ordem_servico_resultado_ck       CHECK ((resultado IS NOT NULL) = (status IN ('AGUARDANDO_RETIRADA', 'ENTREGUE'))),
    CONSTRAINT ordem_servico_entregue_em_ck     CHECK ((entregue_em IS NOT NULL) = (status = 'ENTREGUE')),
    CONSTRAINT ordem_servico_garantia_dias_ck   CHECK ((garantia_dias IS NOT NULL)
        = (status = 'ENTREGUE' AND resultado IS NOT DISTINCT FROM 'REPARADO')),
    CONSTRAINT ordem_servico_garantia_ate_ck    CHECK ((garantia_ate IS NOT NULL)
        = (status = 'ENTREGUE' AND resultado IS NOT DISTINCT FROM 'REPARADO')),
    CONSTRAINT ordem_servico_garantia_dias_positivo_ck CHECK (garantia_dias IS NULL OR garantia_dias > 0),
    CONSTRAINT ordem_servico_diagnostico_ck     CHECK (status IN ('RECEBIDA', 'EM_DIAGNOSTICO', 'CANCELADA')
        OR (diagnostico IS NOT NULL AND btrim(diagnostico) <> '')),
    CONSTRAINT ordem_servico_garantia_de_si_ck  CHECK (os_garantia_de_id IS NULL OR os_garantia_de_id <> id)
);

CREATE INDEX ordem_servico_fila_idx ON ordem_servico (empresa_id, status);
CREATE INDEX ordem_servico_equipamento_idx ON ordem_servico (equipamento_id);

-- Somente inserção: um trigger rejeita UPDATE e DELETE.
CREATE TABLE historico_os (
    id               bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id       bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    ordem_servico_id bigint      NOT NULL,
    status_anterior  text,
    status_novo      text        NOT NULL,
    observacao       text,
    -- Nulo quando a ação veio do link público.
    usuario_id       bigint,
    origem           text        NOT NULL,
    criado_em        timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT historico_os_ordem_servico_fk FOREIGN KEY (ordem_servico_id, empresa_id)
        REFERENCES ordem_servico (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT historico_os_usuario_fk       FOREIGN KEY (usuario_id, empresa_id)
        REFERENCES usuario (id, empresa_id) ON DELETE RESTRICT,

    CONSTRAINT historico_os_status_novo_ck   CHECK (status_novo IN ('RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO',
        'EM_REPARO', 'AGUARDANDO_RETIRADA', 'ENTREGUE', 'CANCELADA')),
    CONSTRAINT historico_os_status_anterior_valor_ck CHECK (status_anterior IS NULL OR status_anterior IN ('RECEBIDA',
        'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO', 'EM_REPARO', 'AGUARDANDO_RETIRADA', 'ENTREGUE', 'CANCELADA')),
    CONSTRAINT historico_os_origem_ck        CHECK (origem IN ('INTERNO', 'LINK_PUBLICO')),
    CONSTRAINT historico_os_criacao_ck       CHECK ((status_anterior IS NULL) = (status_novo = 'RECEBIDA')),
    CONSTRAINT historico_os_mudanca_ck       CHECK (status_anterior IS DISTINCT FROM status_novo),
    CONSTRAINT historico_os_usuario_origem_ck CHECK ((usuario_id IS NULL) = (origem = 'LINK_PUBLICO')),
    CONSTRAINT historico_os_observacao_ck    CHECK (
        CASE
            WHEN status_novo = 'CANCELADA'
                OR (status_novo = 'AGUARDANDO_APROVACAO' AND status_anterior IN ('EM_REPARO', 'AGUARDANDO_RETIRADA'))
            THEN observacao IS NOT NULL AND btrim(observacao) <> ''
            ELSE true
        END)
);

CREATE INDEX historico_os_ordem_servico_idx ON historico_os (ordem_servico_id, criado_em);

CREATE FUNCTION rejeitar_alteracao() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'A tabela % aceita somente inserções', TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER historico_os_somente_insercao
    BEFORE UPDATE OR DELETE ON historico_os
    FOR EACH ROW EXECUTE FUNCTION rejeitar_alteracao();
