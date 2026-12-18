package com.fixflow.usuario;

import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Senha e versão da sessão mudam só por {@link UsuarioRepository#trocarSenha}. */
@Entity
public class Usuario {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long empresaId;

	private String nome;

	private String email;

	private String senhaHash;

	@Enumerated(EnumType.STRING)
	private Papel papel;

	private boolean ativo;

	private boolean deveTrocarSenha;

	/** Incrementada para invalidar as sessões abertas. Não é o lock otimista do JPA. */
	private int versaoSessao;

	protected Usuario() {
	}

	public static Usuario novoDono(Long empresaId, String nome, String email, String senhaHash) {
		Usuario usuario = new Usuario();
		usuario.empresaId = empresaId;
		usuario.nome = nome;
		usuario.email = normalizarEmail(email);
		usuario.senhaHash = senhaHash;
		usuario.papel = Papel.DONO;
		usuario.ativo = true;
		usuario.deveTrocarSenha = false;
		return usuario;
	}

	public static String normalizarEmail(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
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

	public String getEmail() {
		return email;
	}

	public String getSenhaHash() {
		return senhaHash;
	}

	public Papel getPapel() {
		return papel;
	}

	public boolean isAtivo() {
		return ativo;
	}

	public boolean isDeveTrocarSenha() {
		return deveTrocarSenha;
	}

	public int getVersaoSessao() {
		return versaoSessao;
	}

}
