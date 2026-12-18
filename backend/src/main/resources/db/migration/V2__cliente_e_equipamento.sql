CREATE TABLE cliente (
    id            bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id    bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    nome          text        NOT NULL,
    -- Só dígitos, com DDD; o código do país é opcional.
    telefone      text        NOT NULL,
    email         text,
    observacoes   text,
    criado_em     timestamptz NOT NULL DEFAULT now(),
    atualizado_em timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT cliente_nome_preenchido_ck        CHECK (btrim(nome) <> ''),
    CONSTRAINT cliente_telefone_ck               CHECK (telefone ~ '^[0-9]{10,13}$'),
    CONSTRAINT cliente_email_preenchido_ck       CHECK (email IS NULL OR btrim(email) <> ''),
    CONSTRAINT cliente_observacoes_preenchida_ck CHECK (observacoes IS NULL OR btrim(observacoes) <> ''),
    CONSTRAINT cliente_id_empresa_uk             UNIQUE (id, empresa_id)
);

-- Telefone não é único: famílias compartilham número.
CREATE INDEX cliente_empresa_telefone_idx ON cliente (empresa_id, telefone);

CREATE TABLE equipamento (
    id           bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empresa_id   bigint      NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    cliente_id   bigint      NOT NULL,
    tipo         text        NOT NULL,
    marca        text        NOT NULL,
    modelo       text        NOT NULL,
    -- IMEI ou número de série.
    numero_serie text,
    criado_em    timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT equipamento_tipo_ck                   CHECK (tipo IN ('CELULAR', 'TABLET', 'NOTEBOOK', 'CONSOLE', 'OUTRO')),
    CONSTRAINT equipamento_marca_preenchida_ck       CHECK (btrim(marca) <> ''),
    CONSTRAINT equipamento_modelo_preenchido_ck      CHECK (btrim(modelo) <> ''),
    CONSTRAINT equipamento_numero_serie_preenchido_ck CHECK (numero_serie IS NULL OR btrim(numero_serie) <> ''),
    -- O cliente precisa ser da mesma empresa do equipamento.
    CONSTRAINT equipamento_cliente_fk FOREIGN KEY (cliente_id, empresa_id)
        REFERENCES cliente (id, empresa_id) ON DELETE RESTRICT,
    CONSTRAINT equipamento_id_empresa_uk             UNIQUE (id, empresa_id)
);

CREATE INDEX equipamento_empresa_numero_serie_idx ON equipamento (empresa_id, numero_serie);
CREATE INDEX equipamento_cliente_idx ON equipamento (cliente_id);
