package com.fixflow.ordemservico;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Link de acompanhamento da OS. A revogação é feita por {@link AcessoPublicoRepository#revogarDaOs}. */
@Entity
class AcessoPublico {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long empresaId;

	@Column(updatable = false)
	private Long ordemServicoId;

	@Column(updatable = false)
	private byte[] tokenHash;

	@Column(updatable = false)
	private Instant criadoEm;

	@Column(updatable = false)
	private Instant expiraEm;

	@Column(insertable = false, updatable = false)
	private Instant revogadoEm;

	@Column(updatable = false)
	private Long criadoPor;

	protected AcessoPublico() {
	}

	static AcessoPublico novo(OrdemServico os, byte[] tokenHash, Instant agora, Instant expiraEm, Long criadoPor) {
		AcessoPublico acesso = new AcessoPublico();
		acesso.empresaId = os.getEmpresaId();
		acesso.ordemServicoId = os.getId();
		acesso.tokenHash = tokenHash;
		acesso.criadoEm = agora;
		acesso.expiraEm = expiraEm;
		acesso.criadoPor = criadoPor;
		return acesso;
	}

	boolean valeEm(Instant instante) {
		return revogadoEm == null && instante.isBefore(expiraEm);
	}

	Long getEmpresaId() {
		return empresaId;
	}

	Long getOrdemServicoId() {
		return ordemServicoId;
	}

	Instant getCriadoEm() {
		return criadoEm;
	}

	Instant getExpiraEm() {
		return expiraEm;
	}

}
