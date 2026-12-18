package com.fixflow.empresa;

import static org.springframework.http.HttpStatus.NOT_FOUND;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.seguranca.UsuarioAutenticado;

/** Dados da loja do usuário logado, como o nome que vai no comprovante. */
@RestController
@RequestMapping("/api/empresa")
class EmpresaController {

	private final EmpresaRepository empresas;

	EmpresaController(EmpresaRepository empresas) {
		this.empresas = empresas;
	}

	@GetMapping
	EmpresaResponse minha(@AuthenticationPrincipal UsuarioAutenticado usuario) {
		Empresa empresa = empresas.findById(usuario.empresaId())
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
		return new EmpresaResponse(empresa.getNome(), empresa.getFusoHorario());
	}

	record EmpresaResponse(String nome, String fusoHorario) {
	}

}
