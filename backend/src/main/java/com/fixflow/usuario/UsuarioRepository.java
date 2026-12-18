package com.fixflow.usuario;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** As versões de sessão têm incremento relativo: atualizações simultâneas nunca repetem uma versão. */
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

	/** Usa o índice único sobre lower(email). */
	@Query("select u from Usuario u where lower(u.email) = lower(:email)")
	Optional<Usuario> buscarPorEmail(String email);

	Optional<Usuario> findByIdAndEmpresaId(Long id, Long empresaId);

	List<Usuario> findByEmpresaIdOrderByNomeAsc(Long empresaId);

	@Query("select count(u) from Usuario u where u.empresaId = :empresaId and u.papel = com.fixflow.usuario.Papel.DONO and u.ativo")
	long contarDonosAtivos(Long empresaId);

	/**
	 * Serializa as mudanças que podem deixar a empresa sem dono ativo. É o mesmo lock
	 * do UPDATE do contador de OS e não bloqueia inserts que referenciam a empresa.
	 */
	@Query(value = "select id from empresa where id = :empresaId for no key update", nativeQuery = true)
	Long travarEmpresa(Long empresaId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update Usuario u
			set u.senhaHash = :senhaHash, u.deveTrocarSenha = false, u.versaoSessao = u.versaoSessao + 1
			where u.id = :id
			""")
	int trocarSenha(Long id, String senhaHash);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update Usuario u
			set u.senhaHash = :senhaHash, u.deveTrocarSenha = true, u.versaoSessao = u.versaoSessao + 1
			where u.id = :id
			""")
	int redefinirSenha(Long id, String senhaHash);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Usuario u set u.ativo = false, u.versaoSessao = u.versaoSessao + 1 where u.id = :id")
	int desativar(Long id);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Usuario u set u.ativo = true where u.id = :id")
	int reativar(Long id);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Usuario u set u.papel = :papel where u.id = :id")
	int mudarPapel(Long id, Papel papel);

}
