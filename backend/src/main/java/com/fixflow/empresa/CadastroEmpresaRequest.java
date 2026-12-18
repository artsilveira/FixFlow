package com.fixflow.empresa;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cadastro de uma nova assistência com o seu dono.
 * {@code fusoHorario} é opcional e, se ausente, assume America/Sao_Paulo.
 * A senha tem no máximo 64 caracteres porque o bcrypt considera só os primeiros 72 bytes.
 *
 * Nomes e e-mail chegam sem espaços nas pontas antes da validação. O {@code strip()}
 * remove também espaços Unicode, como U+2003, que o {@code @NotBlank} sozinho não
 * reconhece: um nome feito só deles passava na validação e quebrava o CHECK do banco.
 */
record CadastroEmpresaRequest(
		@NotBlank @Size(max = 120) String nomeEmpresa,
		@Size(max = 64) String fusoHorario,
		@NotBlank @Size(max = 120) String nomeDono,
		@NotBlank @Email @Size(max = 254) String email,
		@NotBlank @Size(min = 8, max = 64) String senha) {

	CadastroEmpresaRequest {
		nomeEmpresa = semEspacosNasPontas(nomeEmpresa);
		nomeDono = semEspacosNasPontas(nomeDono);
		email = semEspacosNasPontas(email);
	}

	private static String semEspacosNasPontas(String texto) {
		return texto == null ? null : texto.strip();
	}
}
