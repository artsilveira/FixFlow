package com.fixflow.ordemservico;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Só existe enquanto o orçamento é rascunho ou depois, congelado: nunca é alterado, só substituído. */
@Entity
class OrcamentoItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long empresaId;

	private Long orcamentoId;

	@Enumerated(EnumType.STRING)
	private TipoItemOrcamento tipo;

	private String descricao;

	private int quantidade;

	private BigDecimal valorUnitario;

	protected OrcamentoItem() {
	}

	static OrcamentoItem de(Orcamento orcamento, ItemOrcamento item) {
		OrcamentoItem novo = new OrcamentoItem();
		novo.empresaId = orcamento.getEmpresaId();
		novo.orcamentoId = orcamento.getId();
		novo.tipo = item.tipo();
		novo.descricao = item.descricao();
		novo.quantidade = item.quantidade();
		novo.valorUnitario = item.valorUnitario();
		return novo;
	}

	Long getOrcamentoId() {
		return orcamentoId;
	}

	ItemOrcamento comoItem() {
		return new ItemOrcamento(tipo, descricao, quantidade, valorUnitario);
	}

}
