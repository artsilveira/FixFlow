package com.fixflow.cliente;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ClienteRepository extends JpaRepository<Cliente, Long> {

	Optional<Cliente> findByIdAndEmpresaId(Long id, Long empresaId);

	List<Cliente> findByEmpresaIdOrderByAtualizadoEmDesc(Long empresaId, Limit limite);

	/** {@code padrao} já vem com os curingas escapados por {@code \}. Ignora maiúsculas e acentos. */
	@Query("""
			select c from Cliente c
			where c.empresaId = :empresaId
				and cast(function('sem_acento', c.nome) as String)
					like cast(function('sem_acento', :padrao) as String) escape '\\'
			order by c.nome""")
	List<Cliente> buscarPorNome(@Param("empresaId") Long empresaId, @Param("padrao") String padrao, Limit limite);

	@Query("""
			select c from Cliente c
			where c.empresaId = :empresaId and c.telefone like :padrao
			order by c.nome""")
	List<Cliente> buscarPorTelefone(@Param("empresaId") Long empresaId, @Param("padrao") String padrao,
			Limit limite);

}
