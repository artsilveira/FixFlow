package com.fixflow.seguranca;

import java.io.Serializable;

/** Papel, empresa e situação não ficam na sessão: {@link SessaoUsuarioFilter} os recarrega a cada requisição. */
record SessaoUsuario(long usuarioId, int versaoSessao) implements Serializable {
}
