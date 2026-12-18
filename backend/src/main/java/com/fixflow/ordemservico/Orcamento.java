package com.fixflow.ordemservico;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * Uma versão do orçamento da OS. Só o rascunho muda; depois do envio, os itens congelam e a versão
 * só recebe a decisão do cliente e, quando outra versão é enviada, a data em que foi substituída.
 * As regras de quando cada passo é permitido ficam no {@link OrcamentoService}, com a OS travada.
 */
@Entity
class Orcamento {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long empresaId;

	@Column(updatable = false)
	private Long ordemServicoId;

	@Column(updatable = false)
	private int numeroVersao;

	@Enumerated(EnumType.STRING)
	private StatusOrcamento status;

	private String observacao;

	private Instant enviadoEm;

	private Instant decididoEm;

	@Enumerated(EnumType.STRING)
	private CanalDecisao canalDecisao;

	private Long decisaoRegistradaPor;

	private String motivoRecusa;

	private Instant substituidoEm;

	@Column(updatable = false)
	private Long criadoPor;

	@Column(updatable = false)
	private Instant criadoEm;

	protected Orcamento() {
	}

	static Orcamento rascunho(OrdemServico os, int numeroVersao, Long criadoPor) {
		Orcamento orcamento = new Orcamento();
		orcamento.empresaId = os.getEmpresaId();
		orcamento.ordemServicoId = os.getId();
		orcamento.numeroVersao = numeroVersao;
		orcamento.status = StatusOrcamento.RASCUNHO;
		orcamento.criadoPor = criadoPor;
		orcamento.criadoEm = Instant.now();
		return orcamento;
	}

	void alterarObservacao(String novaObservacao) {
		exigirStatus(StatusOrcamento.RASCUNHO);
		observacao = novaObservacao;
	}

	void enviar() {
		exigirStatus(StatusOrcamento.RASCUNHO);
		status = StatusOrcamento.ENVIADO;
		enviadoEm = Instant.now();
	}

	void aprovar(CanalDecisao canal, Long registradaPor) {
		decidir(StatusOrcamento.APROVADO, canal, registradaPor);
	}

	void recusar(CanalDecisao canal, Long registradaPor, String motivo) {
		decidir(StatusOrcamento.RECUSADO, canal, registradaPor);
		motivoRecusa = motivo;
	}

	/** A versão decidida deixa de valer quando outra é enviada, mas guarda a decisão que teve. */
	void substituir() {
		if (status != StatusOrcamento.APROVADO && status != StatusOrcamento.RECUSADO) {
			throw new IllegalStateException("Só uma versão decidida é substituída");
		}
		substituidoEm = Instant.now();
	}

	private void decidir(StatusOrcamento decisao, CanalDecisao canal, Long registradaPor) {
		exigirStatus(StatusOrcamento.ENVIADO);
		status = decisao;
		decididoEm = Instant.now();
		canalDecisao = canal;
		decisaoRegistradaPor = registradaPor;
	}

	private void exigirStatus(StatusOrcamento esperado) {
		if (status != esperado) {
			throw new IllegalStateException("Orçamento em %s, esperado %s".formatted(status, esperado));
		}
	}

	Long getId() {
		return id;
	}

	Long getEmpresaId() {
		return empresaId;
	}

	int getNumeroVersao() {
		return numeroVersao;
	}

	StatusOrcamento getStatus() {
		return status;
	}

	String getObservacao() {
		return observacao;
	}

	Instant getEnviadoEm() {
		return enviadoEm;
	}

	Instant getDecididoEm() {
		return decididoEm;
	}

	CanalDecisao getCanalDecisao() {
		return canalDecisao;
	}

	String getMotivoRecusa() {
		return motivoRecusa;
	}

	Instant getSubstituidoEm() {
		return substituidoEm;
	}

}
