package com.fixflow.empresa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * A assistência técnica: o tenant ao qual todos os dados pertencem.
 * Só as colunas usadas pela aplicação são mapeadas; as demais usam os
 * valores padrão do banco (docs/modelagem.md).
 */
@Entity
public class Empresa {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String nome;

	/** Zona regional IANA, definida no cadastro e não editável. */
	@Column(updatable = false)
	private String fusoHorario;

	protected Empresa() {
	}

	Empresa(String nome, String fusoHorario) {
		this.nome = nome;
		this.fusoHorario = fusoHorario;
	}

	public Long getId() {
		return id;
	}

	public String getNome() {
		return nome;
	}

	public String getFusoHorario() {
		return fusoHorario;
	}

}
