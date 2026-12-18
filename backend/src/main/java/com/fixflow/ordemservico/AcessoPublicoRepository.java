package com.fixflow.ordemservico;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AcessoPublicoRepository extends JpaRepository<AcessoPublico, Long> {

	Optional<AcessoPublico> findByTokenHash(byte[] tokenHash);

	Optional<AcessoPublico> findByOrdemServicoIdAndRevogadoEmIsNull(Long ordemServicoId);

	/** Devolve quantos links foram revogados: zero ou um. Chamar com a OS travada. */
	@Modifying(flushAutomatically = true)
	@Query("""
			update AcessoPublico a set a.revogadoEm = :agora
			where a.ordemServicoId = :ordemServicoId and a.revogadoEm is null""")
	int revogarDaOs(@Param("ordemServicoId") Long ordemServicoId, @Param("agora") Instant agora);

}
