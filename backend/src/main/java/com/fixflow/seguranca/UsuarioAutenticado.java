package com.fixflow.seguranca;

import com.fixflow.usuario.Papel;
import com.fixflow.usuario.Usuario;

/**
 * O usuário da requisição atual, montado com os dados recém-lidos do banco.
 * É a única fonte de {@code empresaId} para as consultas (ADR 0002).
 * Nos controllers: {@code @AuthenticationPrincipal UsuarioAutenticado usuario}.
 */
public record UsuarioAutenticado(long id, long empresaId, String nome, String email, Papel papel,
		boolean deveTrocarSenha) {

	static UsuarioAutenticado de(Usuario usuario) {
		return new UsuarioAutenticado(usuario.getId(), usuario.getEmpresaId(), usuario.getNome(),
				usuario.getEmail(), usuario.getPapel(), usuario.isDeveTrocarSenha());
	}

}
