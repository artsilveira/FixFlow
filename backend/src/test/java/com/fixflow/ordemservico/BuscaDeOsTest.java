package com.fixflow.ordemservico;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fixflow.ApiDeTeste;
import com.fixflow.TesteIntegracao;
import com.jayway.jsonpath.JsonPath;

@TesteIntegracao
class BuscaDeOsTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Autowired
	JdbcTemplate jdbc;

	ApiDaOs ordens;

	MockHttpSession dono;

	@BeforeEach
	void cenario() throws Exception {
		ordens = new ApiDaOs(mvc, jdbc);
		dono = api.novaEmpresa();
		long joao = cliente("João Araújo", "11955554444");
		ordens.abrir(dono, equipamento(joao, "Samsung", "Galaxy S21", "SN-ABC-123"), "");
		ordens.abrir(dono, ordens.novoEquipamento(dono), "");
		long cancelada = ordens.idDe(ordens.abrir(dono, equipamento(joao, "Apple", "iPad Air", null), ""));
		ordens.cancelar(dono, cancelada, 0, "Desistiu").andExpect(status().isOk());
	}

	@Test
	void buscaPeloNumeroComoNaEtiqueta() throws Exception {
		buscar("0002").andExpect(jsonPath("$[*].numero", contains(2)));
	}

	@Test
	void buscaPeloNomeSemAcentoEIncluiAsEncerradas() throws Exception {
		buscar("joao araujo").andExpect(jsonPath("$[*].numero", contains(3, 1)));
	}

	@Test
	void buscaPeloTelefoneComPontuacao() throws Exception {
		buscar("5555-44").andExpect(jsonPath("$[*].numero", contains(3, 1)));
	}

	@Test
	void buscaPeloAparelhoEPeloNumeroDeSerie() throws Exception {
		buscar("galaxy").andExpect(jsonPath("$[*].numero", contains(1)));
		buscar("samsung galaxy s2").andExpect(jsonPath("$[*].numero", contains(1)));
		buscar("abc-1").andExpect(jsonPath("$[*].numero", contains(1)));
	}

	@Test
	void curingasSaoTexto() throws Exception {
		buscar("%").andExpect(jsonPath("$", empty()));
	}

	@Test
	void naoEncontraOsDeOutraEmpresa() throws Exception {
		mvc.perform(get("/api/ordens").param("busca", "joao").session(api.novaEmpresa()))
				.andExpect(jsonPath("$", empty()));
	}

	@Test
	void devolveONomeDaLoja() throws Exception {
		mvc.perform(get("/api/empresa").session(dono))
				.andExpect(jsonPath("$.nome").isNotEmpty())
				.andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"));
	}

	private ResultActions buscar(String termo) throws Exception {
		return mvc.perform(get("/api/ordens").param("busca", termo).session(dono)).andExpect(status().isOk());
	}

	private long cliente(String nome, String telefone) throws Exception {
		String resposta = mvc.perform(post("/api/clientes").session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"nome": "%s", "telefone": "%s"}""".formatted(nome, telefone)))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(resposta, "$.id")).longValue();
	}

	private long equipamento(long clienteId, String marca, String modelo, String serie) throws Exception {
		return ordens.idDe(mvc.perform(post("/api/clientes/{id}/equipamentos", clienteId).session(dono)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"tipo": "CELULAR", "marca": "%s", "modelo": "%s", "numeroSerie": %s}"""
						.formatted(marca, modelo, serie == null ? "null" : "\"" + serie + "\""))));
	}

}
