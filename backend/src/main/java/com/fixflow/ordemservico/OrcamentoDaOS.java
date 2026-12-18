package com.fixflow.ordemservico;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Uma versão do orçamento com seus itens e o total, que não é armazenado. */
record OrcamentoDaOS(Long id, int numeroVersao, StatusOrcamento status, String observacao, Instant enviadoEm,
		Instant decididoEm, CanalDecisao canalDecisao, String motivoRecusa, Instant substituidoEm,
		List<ItemOrcamento> itens, BigDecimal total) {

	static OrcamentoDaOS de(Orcamento orcamento, List<ItemOrcamento> itens) {
		BigDecimal total = itens.stream().map(ItemOrcamento::subtotal).reduce(new BigDecimal("0.00"), BigDecimal::add);
		return new OrcamentoDaOS(orcamento.getId(), orcamento.getNumeroVersao(), orcamento.getStatus(),
				orcamento.getObservacao(), orcamento.getEnviadoEm(), orcamento.getDecididoEm(),
				orcamento.getCanalDecisao(), orcamento.getMotivoRecusa(), orcamento.getSubstituidoEm(), itens, total);
	}

}
