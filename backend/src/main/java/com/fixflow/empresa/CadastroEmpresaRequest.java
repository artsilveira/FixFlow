package com.fixflow.empresa;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A senha tem no máximo 64 caracteres porque o bcrypt considera só os primeiros 72 bytes.
 * O {@code strip()} roda antes da validação porque o {@code @NotBlank} não trata
 * espaços Unicode (como U+2003) como brancos.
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
