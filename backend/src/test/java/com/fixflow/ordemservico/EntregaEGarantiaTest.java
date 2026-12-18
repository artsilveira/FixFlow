package com.fixflow.ordemservico;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.ZoneId;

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
class EntregaEGarantiaTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Autowired
	JdbcTemplate jdbc;

	ApiDaOs ordens;

	MockHttpSession dono;

	@BeforeEach
	void prepararApi() throws Exception {
		ordens = new ApiDaOs(mvc, jdbc);
		dono = api.novaEmpresa();
	}

	@Test
	void entregaDeReparadoGravaAGarantiaPadraoNoFusoDaLoja() throws Exception {
		long os = ordens.osReparada(dono);

		String resposta = ordens.acao(dono, os, "entregar", 6).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ENTREGUE"))
				.andExpect(jsonPath("$.resultado").value("REPARADO"))
				.andExpect(jsonPath("$.garantiaDias").value(90))
				.andReturn().getResponse().getContentAsString();

		Instant entregueEm = Instant.parse(JsonPath.read(resposta, "$.entregueEm"));
		String esperada = entregueEm.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate().plusDays(90).toString();
		mvc.perform(get("/api/ordens/{id}", os).session(dono)).andExpect(jsonPath("$.garantiaAte").value(esperada));
	}

	@Test
	void entregaSemConsertoNaoTemGarantia() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		ordens.acao(dono, os, "iniciar-diagnostico", 0);
		ordens.diagnostico(dono, os, 1, "Placa oxidada");
		ordens.acao(dono, os, "concluir-sem-conserto", 2).andExpect(status().isOk());

		ordens.acao(dono, os, "entregar", 3).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ENTREGUE"))
				.andExpect(jsonPath("$.resultado").value("SEM_CONSERTO"))
				.andExpect(jsonPath("$.entregueEm").isNotEmpty())
				.andExpect(jsonPath("$.garantiaAte", nullValue()));
	}

	@Test
	void soEntregaQuemEstaAguardandoRetirada() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		ordens.acao(dono, os, "entregar", 0).andExpect(status().isConflict());
	}

	@Test
	void entregueNaoPodeSerCancelada() throws Exception {
		long os = ordens.osReparada(dono);
		ordens.acao(dono, os, "entregar", 6).andExpect(status().isOk());

		ordens.cancelar(dono, os, 7, "Engano").andExpect(status().isConflict());
	}

	@Test
	void retornoDentroDoPrazoApontaAOriginal() throws Exception {
		long equipamento = ordens.novoEquipamento(dono);
		long original = ordens.osReparada(dono, equipamento);
		ordens.acao(dono, original, "entregar", 6).andExpect(status().isOk());

		abrirRetorno(equipamento, original).andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("RECEBIDA"))
				.andExpect(jsonPath("$.retornoEmGarantia.osOriginalId").value(original))
				.andExpect(jsonPath("$.retornoEmGarantia.numeroOriginal").value(1))
				.andExpect(jsonPath("$.retornoEmGarantia.dentroDoPrazo").value(true));
	}

	@Test
	void retornoForaDoPrazoEhAbertoComAviso() throws Exception {
		long equipamento = ordens.novoEquipamento(dono);
		long original = ordens.osReparada(dono, equipamento);
		ordens.acao(dono, original, "entregar", 6).andExpect(status().isOk());
		jdbc.update("update ordem_servico set garantia_ate = current_date - 1 where id = ?", original);

		abrirRetorno(equipamento, original).andExpect(status().isCreated())
				.andExpect(jsonPath("$.retornoEmGarantia.dentroDoPrazo").value(false));
	}

	@Test
	void semGarantiaNaoHaRetorno() throws Exception {
		long equipamento = ordens.novoEquipamento(dono);
		long original = ordens.osReparada(dono, equipamento);

		abrirRetorno(equipamento, original).andExpect(status().isConflict());
	}

	@Test
	void retornoSoDoMesmoAparelho() throws Exception {
		long original = ordens.osReparada(dono);
		ordens.acao(dono, original, "entregar", 6).andExpect(status().isOk());

		abrirRetorno(ordens.novoEquipamento(dono), original).andExpect(status().isConflict());
	}

	@Test
	void retornoDeOsDeOutraEmpresaRespondeNaoEncontrada() throws Exception {
		long original = ordens.osReparada(dono);
		ordens.acao(dono, original, "entregar", 6).andExpect(status().isOk());
		MockHttpSession outra = api.novaEmpresa();

		mvc.perform(post("/api/ordens").session(outra).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"equipamentoId": %d, "osGarantiaDeId": %d, "defeitoRelatado": "Voltou",
						"estadoEntrada": "Igual"}""".formatted(ordens.novoEquipamento(outra), original)))
				.andExpect(status().isNotFound());
		ordens.acao(outra, original, "entregar", 7).andExpect(status().isNotFound());
	}

	@Test
	void listaTodasAsOsDoClienteSoDaEmpresa() throws Exception {
		String cliente = mvc.perform(post("/api/clientes").session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"nome": "João", "telefone": "11977776666"}"""))
				.andReturn().getResponse().getContentAsString();
		long clienteId = ((Number) JsonPath.read(cliente, "$.id")).longValue();
		long equipamento = ordens.idDe(mvc.perform(post("/api/clientes/{id}/equipamentos", clienteId).session(dono)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"tipo": "TABLET", "marca": "Samsung", "modelo": "Tab A"}""")));
		long entregue = ordens.osReparada(dono, equipamento);
		ordens.acao(dono, entregue, "entregar", 6).andExpect(status().isOk());
		ordens.abrir(dono, equipamento, "");
		ordens.abrir(dono, ordens.novoEquipamento(dono), "");

		mvc.perform(get("/api/ordens").param("clienteId", String.valueOf(clienteId)).session(dono))
				.andExpect(jsonPath("$[*].status", contains("RECEBIDA", "ENTREGUE")));
		mvc.perform(get("/api/ordens").param("clienteId", String.valueOf(clienteId)).session(api.novaEmpresa()))
				.andExpect(jsonPath("$").isEmpty());
	}

	private ResultActions abrirRetorno(long equipamento, long original) throws Exception {
		return mvc.perform(post("/api/ordens").session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"equipamentoId": %d, "osGarantiaDeId": %d, "defeitoRelatado": "Tela voltou a falhar",
						"estadoEntrada": "Sem danos novos"}""".formatted(equipamento, original)));
	}

}
