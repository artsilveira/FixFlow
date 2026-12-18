package com.fixflow.ordemservico;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Toda consulta parte de uma OS já filtrada pela empresa. */
interface OrcamentoRepository extends JpaRepository<Orcamento, Long> {

	List<Orcamento> findByOrdemServicoIdOrderByNumeroVersaoDesc(Long ordemServicoId);

	Optional<Orcamento> findByIdAndOrdemServicoId(Long id, Long ordemServicoId);

	Optional<Orcamento> findByOrdemServicoIdAndStatus(Long ordemServicoId, StatusOrcamento status);

	/** A versão decidida que ainda vale; os índices do banco garantem que há no máximo uma. */
	Optional<Orcamento> findByOrdemServicoIdAndSubstituidoEmIsNullAndStatusIn(Long ordemServicoId,
			Collection<StatusOrcamento> status);

	@Query("select coalesce(max(o.numeroVersao), 0) + 1 from Orcamento o where o.ordemServicoId = :ordemServicoId")
	int proximaVersao(@Param("ordemServicoId") Long ordemServicoId);

}
