package com.fixflow.cliente;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Cliente {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long empresaId;

	private String nome;

	private String telefone;

	private String email;

	private String observacoes;

	@Column(updatable = false)
	private Instant criadoEm;

	private Instant atualizadoEm;

	protected Cliente() {
	}

	static Cliente novo(Long empresaId, DadosCliente dados) {
		Cliente cliente = new Cliente();
		cliente.empresaId = empresaId;
		cliente.criadoEm = Instant.now();
		cliente.atualizar(dados);
		return cliente;
	}

	void atualizar(DadosCliente dados) {
		nome = dados.nome();
		telefone = dados.telefone();
		email = dados.email();
		observacoes = dados.observacoes();
		atualizadoEm = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Long getEmpresaId() {
		return empresaId;
	}

	public String getNome() {
		return nome;
	}

	public String getTelefone() {
		return telefone;
	}

	public String getEmail() {
		return email;
	}

	public String getObservacoes() {
		return observacoes;
	}

	/** Campos editáveis, já normalizados pela requisição. */
	record DadosCliente(String nome, String telefone, String email, String observacoes) {
	}

}
