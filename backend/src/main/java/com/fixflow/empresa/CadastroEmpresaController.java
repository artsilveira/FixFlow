package com.fixflow.empresa;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fixflow.usuario.Usuario;

import jakarta.validation.Valid;

@RestController
class CadastroEmpresaController {

	private final CadastroEmpresaService cadastroEmpresaService;

	CadastroEmpresaController(CadastroEmpresaService cadastroEmpresaService) {
		this.cadastroEmpresaService = cadastroEmpresaService;
	}

	@PostMapping("/api/cadastro")
	@ResponseStatus(HttpStatus.CREATED)
	CadastroEmpresaResponse cadastrar(@Valid @RequestBody CadastroEmpresaRequest request) {
		Usuario dono = cadastroEmpresaService.cadastrar(request);
		return new CadastroEmpresaResponse(dono.getEmpresaId(), dono.getId());
	}

	/** Dois cadastros simultâneos com o mesmo e-mail: o índice único do banco recusa o segundo. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail emailDuplicadoConcorrente() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "E-mail já cadastrado");
	}

	record CadastroEmpresaResponse(Long empresaId, Long usuarioId) {
	}

}
