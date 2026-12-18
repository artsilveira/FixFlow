package com.fixflow.seguranca;

import com.fixflow.usuario.Papel;
import com.fixflow.usuario.Usuario;

/** Única fonte de {@code empresaId} para as consultas (ADR 0002). */
public record UsuarioAutenticado(long id, long empresaId, String nome, String email, Papel papel,
		boolean deveTrocarSenha) {

	static UsuarioAutenticado de(Usuario usuario) {
		return new UsuarioAutenticado(usuario.getId(), usuario.getEmpresaId(), usuario.getNome(),
				usuario.getEmail(), usuario.getPapel(), usuario.isDeveTrocarSenha());
	}

}
