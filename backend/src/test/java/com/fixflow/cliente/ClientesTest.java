package com.fixflow.cliente;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fixflow.ApiDeTeste;
import com.fixflow.TesteIntegracao;
import com.jayway.jsonpath.JsonPath;

@TesteIntegracao
class ClientesTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Test
	void funcionarioCadastraClienteComTelefoneGuardadoSoComDigitos() throws Exception {
		MockHttpSession funcionario = api.novoFuncionario(api.novaEmpresa());

		long id = criarCliente(funcionario, """
				{"nome": "  Maria Souza ", "telefone": "(11) 98888-7777", "email": " ", "observacoes": ""}""");

		mvc.perform(get("/api/clientes/{id}", id).session(funcionario))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cliente.nome").value("Maria Souza"))
				.andExpect(jsonPath("$.cliente.telefone").value("11988887777"))
				.andExpect(jsonPath("$.cliente.email").isEmpty())
				.andExpect(jsonPath("$.cliente.observacoes").isEmpty())
				.andExpect(jsonPath("$.equipamentos", empty()));
	}

	@Test
	void recusaTelefoneSemDddOuComDigitosDemais() throws Exception {
		MockHttpSession dono = api.novaEmpresa();

		enviarCliente(dono, cliente("Maria", "98888-7777")).andExpect(status().isBadRequest());
		enviarCliente(dono, cliente("Maria", "+55 11 98888-77770")).andExpect(status().isBadRequest());
		enviarCliente(dono, cliente("Maria", "+55 (11) 98888-7777")).andExpect(status().isCreated());
	}

	@Test
	void buscaPorParteDoNomeOuDoTelefoneSoNaPropriaEmpresa() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		criarCliente(donoA, cliente("Maria Souza", "11988887777"));
		criarCliente(donoA, cliente("Mário Lima", "21977776666"));
		criarCliente(donoA, cliente("João Pereira", "11955554444"));
		criarCliente(donoB, cliente("Maria de Outra Loja", "11988887777"));

		buscar(donoA, "mari").andExpect(jsonPath("$[*].nome", containsInAnyOrder("Maria Souza", "Mário Lima")));
		buscar(donoA, "JOAO").andExpect(jsonPath("$[*].nome", contains("João Pereira")));
		buscar(donoA, "8888-7").andExpect(jsonPath("$[*].nome", contains("Maria Souza")));
		buscar(donoA, "(11) 9").andExpect(jsonPath("$[*].nome", contains("João Pereira", "Maria Souza")));
		buscar(donoA, "").andExpect(jsonPath("$[*].nome", contains("João Pereira", "Mário Lima", "Maria Souza")));
	}

	@Test
	void curingasDaBuscaSaoTratadosComoTexto() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		criarCliente(dono, cliente("Ana 100% Silva", "11988887777"));
		criarCliente(dono, cliente("Ana Silva", "11988887776"));

		buscar(dono, "a 100%").andExpect(jsonPath("$[*].nome", contains("Ana 100% Silva")));
		buscar(dono, "a_s").andExpect(jsonPath("$", empty()));
	}

	@Test
	void edicaoDoClienteSobrescreveOsDados() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long id = criarCliente(dono, """
				{"nome": "Maria", "telefone": "11988887777", "email": "maria@exemplo.com"}""");

		mvc.perform(put("/api/clientes/{id}", id).session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"nome": "Maria Souza", "telefone": "11 3333-4444", "observacoes": "Prefere WhatsApp"}"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nome").value("Maria Souza"))
				.andExpect(jsonPath("$.telefone").value("1133334444"))
				.andExpect(jsonPath("$.email").isEmpty())
				.andExpect(jsonPath("$.observacoes").value("Prefere WhatsApp"));
	}

	@Test
	void equipamentoECadastradoEEditadoNoCliente() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long clienteId = criarCliente(dono, cliente("Maria", "11988887777"));

		long equipamentoId = criarEquipamento(dono, clienteId, """
				{"tipo": "CELULAR", "marca": " Apple ", "modelo": "iPhone 12", "numeroSerie": ""}""");
		enviarEquipamento(dono, clienteId, equipamentoId, """
				{"tipo": "CELULAR", "marca": "Apple", "modelo": "iPhone 12 Pro", "numeroSerie": "356789012345678"}""")
				.andExpect(status().isOk());

		mvc.perform(get("/api/clientes/{id}", clienteId).session(dono))
				.andExpect(jsonPath("$.equipamentos[0].marca").value("Apple"))
				.andExpect(jsonPath("$.equipamentos[0].modelo").value("iPhone 12 Pro"))
				.andExpect(jsonPath("$.equipamentos[0].numeroSerie").value("356789012345678"));
	}

	@Test
	void recusaTipoDeEquipamentoForaDaLista() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long clienteId = criarCliente(dono, cliente("Maria", "11988887777"));

		mvc.perform(post("/api/clientes/{id}/equipamentos", clienteId).session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"tipo": "GELADEIRA", "marca": "Brastemp", "modelo": "X"}"""))
				.andExpect(status().isBadRequest());
	}

	@Test
	void equipamentoNaoPodeSerEditadoPorOutroCliente() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long maria = criarCliente(dono, cliente("Maria", "11988887777"));
		long joao = criarCliente(dono, cliente("João", "11955554444"));
		long celular = criarEquipamento(dono, maria, equipamento());

		enviarEquipamento(dono, joao, celular, equipamento()).andExpect(status().isNotFound());
	}

	@Test
	void clienteDeOutraEmpresaNaoApareceENaoEAlterado() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		long clienteDeA = criarCliente(donoA, cliente("Maria", "11988887777"));
		long equipamentoDeA = criarEquipamento(donoA, clienteDeA, equipamento());

		mvc.perform(get("/api/clientes/{id}", clienteDeA).session(donoB)).andExpect(status().isNotFound());
		mvc.perform(put("/api/clientes/{id}", clienteDeA).session(donoB).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content(cliente("Invasor", "11900000000")))
				.andExpect(status().isNotFound());
		mvc.perform(post("/api/clientes/{id}/equipamentos", clienteDeA).session(donoB).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content(equipamento()))
				.andExpect(status().isNotFound());
		enviarEquipamento(donoB, clienteDeA, equipamentoDeA, equipamento()).andExpect(status().isNotFound());
		buscar(donoB, "Maria").andExpect(jsonPath("$", empty()));
	}

	@Test
	void semSessaoNaoAcessaClientes() throws Exception {
		mvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());
	}

	private static String cliente(String nome, String telefone) {
		return """
				{"nome": "%s", "telefone": "%s"}""".formatted(nome, telefone);
	}

	private static String equipamento() {
		return """
				{"tipo": "CELULAR", "marca": "Samsung", "modelo": "Galaxy A54"}""";
	}

	private ResultActions enviarCliente(MockHttpSession sessao, String json) throws Exception {
		return mvc.perform(post("/api/clientes").session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private long criarCliente(MockHttpSession sessao, String json) throws Exception {
		String resposta = enviarCliente(sessao, json).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(resposta, "$.id")).longValue();
	}

	private long criarEquipamento(MockHttpSession sessao, long clienteId, String json) throws Exception {
		String resposta = mvc.perform(post("/api/clientes/{id}/equipamentos", clienteId).session(sessao)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(resposta, "$.id")).longValue();
	}

	private ResultActions enviarEquipamento(MockHttpSession sessao, long clienteId, long equipamentoId, String json)
			throws Exception {
		return mvc.perform(put("/api/clientes/{clienteId}/equipamentos/{id}", clienteId, equipamentoId)
				.session(sessao).with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions buscar(MockHttpSession sessao, String termo) throws Exception {
		return mvc.perform(get("/api/clientes").param("busca", termo).session(sessao)).andExpect(status().isOk());
	}

}
