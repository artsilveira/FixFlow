package com.fixflow.usuario;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

	/** Usa o índice único sobre lower(email). */
	@Query("select u from Usuario u where lower(u.email) = lower(:email)")
	Optional<Usuario> buscarPorEmail(String email);

	/** Incremento relativo: duas trocas simultâneas nunca resultam na mesma versão. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update Usuario u
			set u.senhaHash = :senhaHash, u.deveTrocarSenha = false, u.versaoSessao = u.versaoSessao + 1
			where u.id = :id
			""")
	int trocarSenha(Long id, String senhaHash);

}
