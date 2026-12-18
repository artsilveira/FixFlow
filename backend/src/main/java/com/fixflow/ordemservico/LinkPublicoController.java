package com.fixflow.ordemservico;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.fixflow.ordemservico.LinkPublicoService.LinkGerado;
import com.fixflow.ordemservico.LinkPublicoService.PaginaDeAcompanhamento;
import com.fixflow.ordemservico.OrdemServicoController.AcaoRequest;
import com.fixflow.ordemservico.OrdemServicoController.OsResponse;
import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.validation.Valid;

/** A loja gera e revoga o link na OS; o cliente o abre sem login, em /api/publico. */
@RestController
class LinkPublicoController {

	private final LinkPublicoService service;

	LinkPublicoController(LinkPublicoService service) {
		this.service = service;
	}

	@PostMapping("/api/ordens/{id}/link")
	LinkGeradoResponse gerar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody AcaoRequest request) {
		LinkGerado gerado = service.gerar(usuario, id, request.versao());
		return new LinkGeradoResponse(gerado.token(), OsResponse.de(gerado.os()));
	}

	@PostMapping("/api/ordens/{id}/link/revogar")
	OsResponse revogar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody AcaoRequest request) {
		return OsResponse.de(service.revogar(usuario, id, request.versao()));
	}

	@GetMapping("/api/publico/os/{token}")
	PaginaDeAcompanhamento consultar(@PathVariable String token) {
		return service.consultar(token);
	}

	record LinkGeradoResponse(String token, OsResponse os) {
	}

}
