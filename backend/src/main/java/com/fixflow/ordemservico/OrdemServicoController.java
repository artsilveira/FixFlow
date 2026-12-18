package com.fixflow.ordemservico;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fixflow.ordemservico.OrdemServico.EntradaDoAparelho;
import com.fixflow.ordemservico.OrdemServicoService.OsDetalhada;
import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** As ações recebem a versão da OS que a tela mostrou; se ela mudou nesse meio tempo, 409. */
@RestController
@RequestMapping("/api/ordens")
class OrdemServicoController {

	private final OrdemServicoService service;

	OrdemServicoController(OrdemServicoService service) {
		this.service = service;
	}

	/** Sem parâmetros, a fila das OS abertas; com cliente, todas as OS dele; com busca, as que casam com o termo. */
	@GetMapping
	List<OsNaFila> listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
			@RequestParam(required = false) Long clienteId, @RequestParam(required = false) String busca) {
		if (busca != null && !busca.isBlank()) {
			return service.buscar(usuario.empresaId(), busca);
		}
		return clienteId == null ? service.listarAbertas(usuario.empresaId())
				: service.listarDoCliente(usuario.empresaId(), clienteId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	OsResponse abrir(@AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody AbrirOsRequest request) {
		OrdemServico os = service.abrir(usuario, request.equipamentoId(), request.osGarantiaDeId(), request.entrada(),
				request.observacao());
		return OsResponse.de(service.detalhar(usuario.empresaId(), os.getId()));
	}

	@GetMapping("/{id}")
	OsResponse detalhar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id) {
		return OsResponse.de(service.detalhar(usuario.empresaId(), id));
	}

	@PutMapping("/{id}/diagnostico")
	OsResponse registrarDiagnostico(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody DiagnosticoRequest request) {
		return OsResponse.de(service.registrarDiagnostico(usuario, id, request.versao(), request.diagnostico(),
				request.previsaoEntrega()));
	}

	@PostMapping("/{id}/iniciar-diagnostico")
	OsResponse iniciarDiagnostico(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody AcaoRequest request) {
		return OsResponse.de(service.iniciarDiagnostico(usuario, id, request.versao(), request.observacao()));
	}

	@PostMapping("/{id}/concluir-sem-conserto")
	OsResponse concluirSemConserto(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody AcaoRequest request) {
		return OsResponse.de(service.concluirSemConserto(usuario, id, request.versao(), request.observacao()));
	}

	@PostMapping("/{id}/concluir-reparo")
	OsResponse concluirReparo(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody AcaoRequest request) {
		return OsResponse.de(service.concluirReparo(usuario, id, request.versao(), request.observacao()));
	}

	@PostMapping("/{id}/entregar")
	OsResponse entregar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody AcaoRequest request) {
		return OsResponse.de(service.entregar(usuario, id, request.versao(), request.observacao()));
	}

	@PostMapping("/{id}/cancelar")
	OsResponse cancelar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody CancelarRequest request) {
		return OsResponse.de(service.cancelar(usuario, id, request.versao(), request.motivo()));
	}

	record AbrirOsRequest(
			@NotNull Long equipamentoId,
			Long osGarantiaDeId,
			@NotBlank @Size(max = 2000) String defeitoRelatado,
			@NotBlank @Size(max = 2000) String estadoEntrada,
			@Size(max = 500) String acessorios,
			LocalDate previsaoEntrega,
			@Size(max = 2000) String observacao) {

		AbrirOsRequest {
			defeitoRelatado = limpar(defeitoRelatado);
			estadoEntrada = limpar(estadoEntrada);
			acessorios = limpar(acessorios);
			observacao = limpar(observacao);
		}

		EntradaDoAparelho entrada() {
			return new EntradaDoAparelho(defeitoRelatado, estadoEntrada, acessorios, previsaoEntrega);
		}

	}

	record AcaoRequest(@NotNull Integer versao, @Size(max = 2000) String observacao) {

		AcaoRequest {
			observacao = limpar(observacao);
		}

	}

	record CancelarRequest(@NotNull Integer versao, @NotBlank @Size(max = 2000) String motivo) {

		CancelarRequest {
			motivo = limpar(motivo);
		}

	}

	record DiagnosticoRequest(@NotNull Integer versao, @Size(max = 4000) String diagnostico,
			LocalDate previsaoEntrega) {

		DiagnosticoRequest {
			diagnostico = limpar(diagnostico);
		}

	}

	record OsResponse(Long id, Long numero, StatusOS status, ResultadoOS resultado, String defeitoRelatado,
			String estadoEntrada, String acessorios, String diagnostico, LocalDate previsaoEntrega,
			Instant criadoEm, Instant entregueEm, Integer garantiaDias, LocalDate garantiaAte, int versao,
			AparelhoDaOS aparelho, List<ItemHistorico> historico, List<OrcamentoDaOS> orcamentos,
			RetornoEmGarantia retornoEmGarantia, LinkPublico linkPublico) {

		static OsResponse de(OsDetalhada detalhe) {
			OrdemServico os = detalhe.os();
			return new OsResponse(os.getId(), os.getNumero(), os.getStatus(), os.getResultado(),
					os.getDefeitoRelatado(), os.getEstadoEntrada(), os.getAcessorios(), os.getDiagnostico(),
					os.getPrevisaoEntrega(), os.getCriadoEm(), os.getEntregueEm(), os.getGarantiaDias(),
					os.getGarantiaAte(), os.getVersao(), detalhe.aparelho(), detalhe.historico(), detalhe.orcamentos(),
					detalhe.retornoEmGarantia(), detalhe.linkPublico());
		}

	}

	/** strip() trata espaços Unicode como brancos; texto vazio vira nulo. */
	static String limpar(String texto) {
		String limpo = texto == null ? null : texto.strip();
		return limpo == null || limpo.isEmpty() ? null : limpo;
	}

}
