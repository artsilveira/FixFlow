package com.fixflow.ordemservico;

import static com.fixflow.ordemservico.OrdemServicoController.limpar;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fixflow.ordemservico.OrdemServicoController.OsResponse;
import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** O orçamento da OS. Toda resposta é a OS inteira, com a versão nova. */
@RestController
@RequestMapping("/api/ordens/{id}/orcamento")
class OrcamentoController {

	private final OrcamentoService service;

	OrcamentoController(OrcamentoService service) {
		this.service = service;
	}

	@PutMapping("/rascunho")
	OsResponse salvarRascunho(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody RascunhoRequest request) {
		return OsResponse.de(service.salvarRascunho(usuario, id, request.versao(), request.observacao(),
				request.itens()));
	}

	@PostMapping("/enviar")
	OsResponse enviar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody EnvioRequest request) {
		return OsResponse.de(service.enviar(usuario, id, request.versao(), request.observacao()));
	}

	@PostMapping("/{orcamentoId}/aprovar")
	OsResponse aprovar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@PathVariable long orcamentoId, @Valid @RequestBody DecisaoRequest request) {
		return OsResponse.de(service.aprovar(usuario, id, orcamentoId, request.versao(), request.canal()));
	}

	@PostMapping("/{orcamentoId}/recusar")
	OsResponse recusar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@PathVariable long orcamentoId, @Valid @RequestBody DecisaoRequest request) {
		return OsResponse.de(service.recusar(usuario, id, orcamentoId, request.versao(), request.canal(),
				request.motivo()));
	}

	record RascunhoRequest(@NotNull Integer versao, @Size(max = 2000) String observacao,
			@NotEmpty @Size(max = 50) List<@Valid @NotNull ItemOrcamento> itens) {

		RascunhoRequest {
			observacao = limpar(observacao);
		}

	}

	record EnvioRequest(@NotNull Integer versao, @Size(max = 2000) String observacao) {

		EnvioRequest {
			observacao = limpar(observacao);
		}

	}

	/** O motivo só é usado na recusa. */
	record DecisaoRequest(@NotNull Integer versao, @NotNull CanalDecisao canal, @Size(max = 2000) String motivo) {

		DecisaoRequest {
			motivo = limpar(motivo);
		}

	}

}
