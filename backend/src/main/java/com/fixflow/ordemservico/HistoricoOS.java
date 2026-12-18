package com.fixflow.ordemservico;

import java.time.Instant;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Somente inserção: o banco rejeita UPDATE e DELETE nesta tabela. */
@Entity
@Immutable
@Table(name = "historico_os")
class HistoricoOS {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long empresaId;

	private Long ordemServicoId;

	@Enumerated(EnumType.STRING)
	private StatusOS statusAnterior;

	@Enumerated(EnumType.STRING)
	private StatusOS statusNovo;

	private String observacao;

	private Long usuarioId;

	@Enumerated(EnumType.STRING)
	private OrigemHistorico origem;

	private Instant criadoEm;

	protected HistoricoOS() {
	}

	static HistoricoOS interno(OrdemServico os, StatusOS anterior, String observacao, Long usuarioId) {
		HistoricoOS historico = new HistoricoOS();
		historico.empresaId = os.getEmpresaId();
		historico.ordemServicoId = os.getId();
		historico.statusAnterior = anterior;
		historico.statusNovo = os.getStatus();
		historico.observacao = observacao;
		historico.usuarioId = usuarioId;
		historico.origem = OrigemHistorico.INTERNO;
		historico.criadoEm = Instant.now();
		return historico;
	}

}
