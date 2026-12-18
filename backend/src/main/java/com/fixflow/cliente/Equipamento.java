package com.fixflow.cliente;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** O cliente dono do aparelho não muda depois do cadastro: as OS antigas continuam dele. */
@Entity
public class Equipamento {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long empresaId;

	@Column(updatable = false)
	private Long clienteId;

	@Enumerated(EnumType.STRING)
	private TipoEquipamento tipo;

	private String marca;

	private String modelo;

	private String numeroSerie;

	protected Equipamento() {
	}

	static Equipamento novo(Long empresaId, Long clienteId, DadosEquipamento dados) {
		Equipamento equipamento = new Equipamento();
		equipamento.empresaId = empresaId;
		equipamento.clienteId = clienteId;
		equipamento.atualizar(dados);
		return equipamento;
	}

	void atualizar(DadosEquipamento dados) {
		tipo = dados.tipo();
		marca = dados.marca();
		modelo = dados.modelo();
		numeroSerie = dados.numeroSerie();
	}

	public Long getId() {
		return id;
	}

	public Long getClienteId() {
		return clienteId;
	}

	public TipoEquipamento getTipo() {
		return tipo;
	}

	public String getMarca() {
		return marca;
	}

	public String getModelo() {
		return modelo;
	}

	public String getNumeroSerie() {
		return numeroSerie;
	}

	record DadosEquipamento(TipoEquipamento tipo, String marca, String modelo, String numeroSerie) {
	}

}
