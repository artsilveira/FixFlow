CREATE EXTENSION IF NOT EXISTS unaccent;

-- Texto em minúsculas e sem acentos, para buscas: "joao" encontra "João".
-- O dicionário explícito torna a função imutável, o que permite usá-la em índices no futuro.
CREATE FUNCTION sem_acento(texto text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    RETURN public.unaccent('public.unaccent'::regdictionary, lower(texto));
