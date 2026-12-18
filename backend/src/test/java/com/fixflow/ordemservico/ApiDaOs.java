package com.fixflow.ordemservico;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fixflow.seguranca.UsuarioAutenticado;
import com.fixflow.usuario.Papel;
import com.jayway.jsonpath.JsonPath;

/** Requisições da API da OS usadas pelos testes de integração deste pacote. */
class ApiDaOs {

	private final MockMvc mvc;
	private final JdbcTemplate jdbc;

	ApiDaOs(MockMvc mvc, JdbcTemplate jdbc) {
		this.mvc = mvc;
		this.jdbc = jdbc;
	}

	long novoEquipamento(MockHttpSession sessao) throws Exception {
		String cliente = mvc.perform(post("/api/clientes").session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"nome": "Maria Souza", "telefone": "11988887777"}"""))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long clienteId = ((Number) JsonPath.read(cliente, "$.id")).longValue();
		return idDe(mvc.perform(post("/api/clientes/{id}/equipamentos", clienteId).session(sessao)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"tipo": "CELULAR", "marca": "Apple", "modelo": "iPhone 12"}""")));
	}

	/** {@code extras} é acrescentado ao JSON, começando por vírgula. */
	ResultActions abrir(MockHttpSession sessao, long equipamentoId, String extras) throws Exception {
		return mvc.perform(post("/api/ordens").session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"equipamentoId": %d, "defeitoRelatado": "Não liga", "estadoEntrada": "Riscos na tampa"%s}"""
						.formatted(equipamentoId, extras)));
	}

	ResultActions acao(MockHttpSession sessao, long os, String acao, int versao) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/{acao}", os, acao).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d}""".formatted(versao)));
	}

	ResultActions diagnostico(MockHttpSession sessao, long os, int versao, String texto) throws Exception {
		return mvc.perform(put("/api/ordens/{id}/diagnostico", os).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "diagnostico": "%s"}""".formatted(versao, texto)));
	}

	ResultActions cancelar(MockHttpSession sessao, long os, int versao, String motivo) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/cancelar", os).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "motivo": "%s"}""".formatted(versao, motivo)));
	}

	long idDe(ResultActions resposta) throws Exception {
		String corpo = resposta.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(corpo, "$.id")).longValue();
	}

	UsuarioAutenticado usuarioDaSessao(MockHttpSession sessao) throws Exception {
		String eu = mvc.perform(get("/api/auth/eu").session(sessao)).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(eu, "$.id")).longValue();
		long empresaId = jdbc.queryForObject("select empresa_id from usuario where id = ?", Long.class, id);
		return new UsuarioAutenticado(id, empresaId, JsonPath.read(eu, "$.nome"), JsonPath.read(eu, "$.email"),
				Papel.valueOf(JsonPath.read(eu, "$.papel")), false);
	}

	/** Dispara as tarefas juntas, depois de todas estarem prontas, e devolve os resultados. */
	static <T> List<T> emParalelo(int quantidade, Callable<T> tarefa) throws Exception {
		CountDownLatch largada = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(quantidade)) {
			List<Future<T>> futuros = new ArrayList<>();
			for (int i = 0; i < quantidade; i++) {
				futuros.add(executor.submit(() -> {
					largada.await();
					return tarefa.call();
				}));
			}
			largada.countDown();
			List<T> resultados = new ArrayList<>();
			for (Future<T> futuro : futuros) {
				resultados.add(futuro.get());
			}
			return resultados;
		}
	}

	/** OS do aparelho de um cliente novo, orçada, aprovada e reparada: aguardando retirada, versão 6. */
	long osReparada(MockHttpSession sessao) throws Exception {
		return osReparada(sessao, novoEquipamento(sessao));
	}

	long osReparada(MockHttpSession sessao, long equipamentoId) throws Exception {
		long os = idDe(abrir(sessao, equipamentoId, ""));
		acao(sessao, os, "iniciar-diagnostico", 0).andExpect(status().isOk());
		diagnostico(sessao, os, 1, "Tela quebrada").andExpect(status().isOk());
		mvc.perform(put("/api/ordens/{id}/orcamento/rascunho", os).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 2, "itens": [{"tipo": "PECA", "descricao": "Tela", "quantidade": 1,
						"valorUnitario": 300}]}""")).andExpect(status().isOk());
		mvc.perform(post("/api/ordens/{id}/orcamento/enviar", os).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 3}""")).andExpect(status().isOk());
		long orcamento = jdbc.queryForObject("select max(id) from orcamento where ordem_servico_id = ?", Long.class,
				os);
		mvc.perform(post("/api/ordens/{id}/orcamento/{orcamento}/aprovar", os, orcamento).session(sessao)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 4, "canal": "BALCAO"}""")).andExpect(status().isOk());
		acao(sessao, os, "concluir-reparo", 5).andExpect(status().isOk());
		return os;
	}

}
