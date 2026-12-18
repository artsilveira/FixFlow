package com.fixflow.cliente;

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

import com.fixflow.cliente.Cliente.DadosCliente;
import com.fixflow.cliente.Equipamento.DadosEquipamento;
import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/clientes")
class ClienteController {

	private final ClienteService clienteService;

	ClienteController(ClienteService clienteService) {
		this.clienteService = clienteService;
	}

	@GetMapping
	List<ClienteResponse> buscar(@AuthenticationPrincipal UsuarioAutenticado usuario,
			@RequestParam(required = false) String busca) {
		return clienteService.buscar(usuario.empresaId(), busca).stream().map(ClienteResponse::de).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ClienteResponse criar(@AuthenticationPrincipal UsuarioAutenticado usuario,
			@Valid @RequestBody ClienteRequest request) {
		return ClienteResponse.de(clienteService.criar(usuario.empresaId(), request.dados()));
	}

	@GetMapping("/{id}")
	ClienteDetalheResponse detalhar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id) {
		return ClienteDetalheResponse.de(clienteService.detalhar(usuario.empresaId(), id));
	}

	@PutMapping("/{id}")
	ClienteResponse atualizar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable long id,
			@Valid @RequestBody ClienteRequest request) {
		return ClienteResponse.de(clienteService.atualizar(usuario.empresaId(), id, request.dados()));
	}

	@PostMapping("/{id}/equipamentos")
	@ResponseStatus(HttpStatus.CREATED)
	EquipamentoResponse adicionarEquipamento(@AuthenticationPrincipal UsuarioAutenticado usuario,
			@PathVariable long id, @Valid @RequestBody EquipamentoRequest request) {
		return EquipamentoResponse.de(clienteService.adicionarEquipamento(usuario.empresaId(), id, request.dados()));
	}

	@PutMapping("/{clienteId}/equipamentos/{id}")
	EquipamentoResponse atualizarEquipamento(@AuthenticationPrincipal UsuarioAutenticado usuario,
			@PathVariable long clienteId, @PathVariable long id, @Valid @RequestBody EquipamentoRequest request) {
		return EquipamentoResponse.de(
				clienteService.atualizarEquipamento(usuario.empresaId(), clienteId, id, request.dados()));
	}

	/** O telefone chega como o usuário digitou e é guardado só com os dígitos. */
	record ClienteRequest(
			@NotBlank @Size(max = 120) String nome,
			@NotNull @Pattern(regexp = "[0-9]{10,13}") String telefone,
			@Email @Size(max = 254) String email,
			@Size(max = 2000) String observacoes) {

		ClienteRequest {
			nome = semEspacos(nome);
			telefone = telefone == null ? null : telefone.replaceAll("\\D", "");
			email = vazioComoNulo(email);
			observacoes = vazioComoNulo(observacoes);
		}

		DadosCliente dados() {
			return new DadosCliente(nome, telefone, email, observacoes);
		}

	}

	record EquipamentoRequest(
			@NotNull TipoEquipamento tipo,
			@NotBlank @Size(max = 60) String marca,
			@NotBlank @Size(max = 120) String modelo,
			@Size(max = 60) String numeroSerie) {

		EquipamentoRequest {
			marca = semEspacos(marca);
			modelo = semEspacos(modelo);
			numeroSerie = vazioComoNulo(numeroSerie);
		}

		DadosEquipamento dados() {
			return new DadosEquipamento(tipo, marca, modelo, numeroSerie);
		}

	}

	record ClienteResponse(Long id, String nome, String telefone, String email, String observacoes) {

		static ClienteResponse de(Cliente cliente) {
			return new ClienteResponse(cliente.getId(), cliente.getNome(), cliente.getTelefone(), cliente.getEmail(),
					cliente.getObservacoes());
		}

	}

	record ClienteDetalheResponse(ClienteResponse cliente, List<EquipamentoResponse> equipamentos) {

		static ClienteDetalheResponse de(ClienteService.ClienteComEquipamentos detalhe) {
			return new ClienteDetalheResponse(ClienteResponse.de(detalhe.cliente()),
					detalhe.equipamentos().stream().map(EquipamentoResponse::de).toList());
		}

	}

	record EquipamentoResponse(Long id, TipoEquipamento tipo, String marca, String modelo, String numeroSerie) {

		static EquipamentoResponse de(Equipamento equipamento) {
			return new EquipamentoResponse(equipamento.getId(), equipamento.getTipo(), equipamento.getMarca(),
					equipamento.getModelo(), equipamento.getNumeroSerie());
		}

	}

	/** strip() trata espaços Unicode (como U+2003) como brancos, ao contrário de trim(). */
	private static String semEspacos(String texto) {
		return texto == null ? null : texto.strip();
	}

	private static String vazioComoNulo(String texto) {
		String limpo = semEspacos(texto);
		return limpo == null || limpo.isEmpty() ? null : limpo;
	}

}
