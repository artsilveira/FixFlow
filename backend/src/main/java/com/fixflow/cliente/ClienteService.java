package com.fixflow.cliente;

import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.cliente.Cliente.DadosCliente;
import com.fixflow.cliente.Equipamento.DadosEquipamento;

/** Todas as operações recebem o empresaId do usuário logado: registro de outra empresa responde 404. */
@Service
class ClienteService {

	static final int LIMITE_DA_BUSCA = 50;

	private final ClienteRepository clientes;
	private final EquipamentoRepository equipamentos;

	ClienteService(ClienteRepository clientes, EquipamentoRepository equipamentos) {
		this.clientes = clientes;
		this.equipamentos = equipamentos;
	}

	/**
	 * Sem letras, o termo é tratado como parte do telefone; com letras, como parte do nome.
	 * Sem termo, vêm os clientes alterados mais recentemente.
	 */
	@Transactional(readOnly = true)
	List<Cliente> buscar(long empresaId, String termo) {
		Limit limite = Limit.of(LIMITE_DA_BUSCA);
		String texto = termo == null ? "" : termo.strip();
		if (texto.isEmpty()) {
			return clientes.findByEmpresaIdOrderByAtualizadoEmDesc(empresaId, limite);
		}
		String digitos = texto.replaceAll("\\D", "");
		if (!digitos.isEmpty() && texto.chars().noneMatch(Character::isLetter)) {
			return clientes.buscarPorTelefone(empresaId, "%" + digitos + "%", limite);
		}
		return clientes.buscarPorNome(empresaId, "%" + escaparCuringas(texto) + "%", limite);
	}

	@Transactional
	Cliente criar(long empresaId, DadosCliente dados) {
		return clientes.save(Cliente.novo(empresaId, dados));
	}

	@Transactional(readOnly = true)
	ClienteComEquipamentos detalhar(long empresaId, long clienteId) {
		Cliente cliente = buscarCliente(empresaId, clienteId);
		return new ClienteComEquipamentos(cliente, equipamentos.findByClienteIdOrderByIdAsc(cliente.getId()));
	}

	@Transactional
	Cliente atualizar(long empresaId, long clienteId, DadosCliente dados) {
		Cliente cliente = buscarCliente(empresaId, clienteId);
		cliente.atualizar(dados);
		return cliente;
	}

	@Transactional
	Equipamento adicionarEquipamento(long empresaId, long clienteId, DadosEquipamento dados) {
		Cliente cliente = buscarCliente(empresaId, clienteId);
		return equipamentos.save(Equipamento.novo(empresaId, cliente.getId(), dados));
	}

	@Transactional
	Equipamento atualizarEquipamento(long empresaId, long clienteId, long equipamentoId, DadosEquipamento dados) {
		Equipamento equipamento = equipamentos.findByIdAndClienteIdAndEmpresaId(equipamentoId, clienteId, empresaId)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Equipamento não encontrado"));
		equipamento.atualizar(dados);
		return equipamento;
	}

	private Cliente buscarCliente(long empresaId, long clienteId) {
		return clientes.findByIdAndEmpresaId(clienteId, empresaId)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Cliente não encontrado"));
	}

	private static String escaparCuringas(String texto) {
		return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	record ClienteComEquipamentos(Cliente cliente, List<Equipamento> equipamentos) {
	}

}
