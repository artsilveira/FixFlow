package com.fixflow.ordemservico;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface OrcamentoItemRepository extends JpaRepository<OrcamentoItem, Long> {

	List<OrcamentoItem> findByOrcamentoIdInOrderById(Collection<Long> orcamentoIds);

	long countByOrcamentoId(Long orcamentoId);

	/** A única exclusão física do sistema: os itens de um rascunho, ao serem trocados. */
	@Modifying
	@Query("delete from OrcamentoItem i where i.orcamentoId = :orcamentoId")
	void apagarDoOrcamento(@Param("orcamentoId") Long orcamentoId);

}
