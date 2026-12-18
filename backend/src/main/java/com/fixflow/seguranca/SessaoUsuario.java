package com.fixflow.seguranca;

import java.io.Serializable;

/**
 * O que fica guardado na sessão HTTP: só o id do usuário e a versão da sessão
 * no momento do login. Papel, empresa e situação são recarregados do banco a
 * cada requisição por {@link SessaoUsuarioFilter}.
 */
record SessaoUsuario(long usuarioId, int versaoSessao) implements Serializable {
}
