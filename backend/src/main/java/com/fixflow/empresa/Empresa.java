package com.fixflow.empresa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Empresa {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String nome;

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
