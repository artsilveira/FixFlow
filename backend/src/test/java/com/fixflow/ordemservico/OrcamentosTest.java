package com.fixflow.ordemservico;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.ApiDeTeste;
import com.fixflow.TesteIntegracao;
import com.fixflow.seguranca.UsuarioAutenticado;

@TesteIntegracao
class OrcamentosTest {

	private static final String ITENS = """
			[{"tipo": "PECA", "descricao": "Tela original", "quantidade": 1, "valorUnitario": 450},
			 {"tipo": "SERVICO", "descricao": "Troca da tela", "quantidade": 1, "valorUnitario": "80.5"}]""";

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	OrcamentoService service;

	ApiDaOs ordens;

	MockHttpSession dono;

	@BeforeEach
	void prepararApi() throws Exception {
		ordens = new ApiDaOs(mvc, jdbc);
		dono = api.novaEmpresa();
	}

	@Test
	void rascunhoCriaAVersao1ComTotal() throws Exception {
		long os = emDiagnosticoComDiagnostico();

		rascunho(os, 2, ITENS).andExpect(status().isOk())
				.andExpect(jsonPath("$.versao").value(3))
				.andExpect(jsonPath("$.orcamentos", hasSize(1)))
				.andExpect(jsonPath("$.orcamentos[0].numeroVersao").value(1))
				.andExpect(jsonPath("$.orcamentos[0].status").value("RASCUNHO"))
				.andExpect(jsonPath("$.orcamentos[0].itens[1].valorUnitario").value(80.5))
				.andExpect(jsonPath("$.orcamentos[0].total").value(530.5));
	}

	@Test
	void salvarORascunhoIgualNaoIncrementaAVersao() throws Exception {
		long os = emDiagnosticoComDiagnostico();
		rascunho(os, 2, ITENS).andExpect(jsonPath("$.versao").value(3));

		rascunho(os, 3, ITENS).andExpect(jsonPath("$.versao").value(3));
		rascunho(os, 3, """
				[{"tipo": "SERVICO", "descricao": "Troca da tela", "quantidade": 1, "valorUnitario": 120}]""")
				.andExpect(jsonPath("$.versao").value(4))
				.andExpect(jsonPath("$.orcamentos", hasSize(1)))
				.andExpect(jsonPath("$.orcamentos[0].itens", hasSize(1)))
				.andExpect(jsonPath("$.orcamentos[0].total").value(120));
	}

	@Test
	void rascunhoSoNasEtapasQueRecebemOrcamento() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		rascunho(os, 0, ITENS).andExpect(status().isConflict());
	}

	@Test
	void rascunhoSemItensEhRecusado() throws Exception {
		long os = emDiagnosticoComDiagnostico();

		rascunho(os, 2, "[]").andExpect(status().isBadRequest());
	}

	@Test
	void enviarLevaAOsParaAguardandoAprovacaoECongelaOsItens() throws Exception {
		long os = emDiagnosticoComDiagnostico();
		rascunho(os, 2, ITENS);

		enviar(os, 3, null).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_APROVACAO"))
				.andExpect(jsonPath("$.orcamentos[0].status").value("ENVIADO"))
				.andExpect(jsonPath("$.orcamentos[0].enviadoEm", notNullValue()));

		rascunho(os, 4, ITENS).andExpect(status().isConflict());
	}

	@Test
	void naoEnviaSemRascunho() throws Exception {
		long os = emDiagnosticoComDiagnostico();

		enviar(os, 2, null).andExpect(status().isConflict());
	}

	@Test
	void aprovarLevaAoReparoEConcluirDeixaPronto() throws Exception {
		long os = enviado();

		decidir(os, orcamentoAtual(os), "aprovar", 4, "TELEFONE", null).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("EM_REPARO"))
				.andExpect(jsonPath("$.orcamentos[0].status").value("APROVADO"))
				.andExpect(jsonPath("$.orcamentos[0].canalDecisao").value("TELEFONE"));
		ordens.acao(dono, os, "concluir-reparo", 5).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_RETIRADA"))
				.andExpect(jsonPath("$.resultado").value("REPARADO"));
	}

	@Test
	void recusarDeixaAguardandoRetiradaComMotivo() throws Exception {
		long os = enviado();

		decidir(os, orcamentoAtual(os), "recusar", 4, "BALCAO", "Achou caro").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_RETIRADA"))
				.andExpect(jsonPath("$.resultado").value("RECUSADO"))
				.andExpect(jsonPath("$.orcamentos[0].motivoRecusa").value("Achou caro"))
				.andExpect(jsonPath("$.historico[3].observacao").value("Achou caro"));
	}

	@Test
	void decisaoRepetidaRespondeSucessoSemAlterarNada() throws Exception {
		long os = enviado();
		long orcamento = orcamentoAtual(os);
		decidir(os, orcamento, "aprovar", 4, "BALCAO", null).andExpect(jsonPath("$.versao").value(5));

		decidir(os, orcamento, "aprovar", 4, "BALCAO", null).andExpect(status().isOk())
				.andExpect(jsonPath("$.versao").value(5))
				.andExpect(jsonPath("$.historico", hasSize(4)));
	}

	@Test
	void recusaDepoisDaAprovacaoRecebe409() throws Exception {
		long os = enviado();
		long orcamento = orcamentoAtual(os);
		decidir(os, orcamento, "aprovar", 4, "BALCAO", null);

		decidir(os, orcamento, "recusar", 5, "BALCAO", null).andExpect(status().isConflict());
	}

	@Test
	void rascunhoNaoPodeSerDecidido() throws Exception {
		long os = emDiagnosticoComDiagnostico();
		rascunho(os, 2, ITENS);

		decidir(os, orcamentoAtual(os), "aprovar", 3, "BALCAO", null).andExpect(status().isConflict());
	}

	@Test
	void decisaoInternaNaoUsaOCanalDoLink() throws Exception {
		long os = enviado();

		decidir(os, orcamentoAtual(os), "aprovar", 4, "LINK_PUBLICO", null).andExpect(status().isBadRequest());
	}

	@Test
	void enviadoDeOsCanceladaNaoPodeSerDecidido() throws Exception {
		long os = enviado();
		long orcamento = orcamentoAtual(os);
		ordens.cancelar(dono, os, 4, "Cliente sumiu").andExpect(status().isOk());

		decidir(os, orcamento, "aprovar", 5, "BALCAO", null).andExpect(status().isConflict());
	}

	@Test
	void revisaoDuranteOReparoSubstituiAVersaoAprovada() throws Exception {
		long os = enviado();
		long v1 = orcamentoAtual(os);
		decidir(os, v1, "aprovar", 4, "BALCAO", null);
		rascunho(os, 5, """
				[{"tipo": "PECA", "descricao": "Conector de carga", "quantidade": 1, "valorUnitario": 90}]""")
				.andExpect(jsonPath("$.orcamentos[0].numeroVersao").value(2));

		enviar(os, 6, null).andExpect(status().isBadRequest());
		enviar(os, 6, "Conector também danificado").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_APROVACAO"))
				.andExpect(jsonPath("$.orcamentos[*].status", contains("ENVIADO", "APROVADO")))
				.andExpect(jsonPath("$.orcamentos[0].substituidoEm", nullValue()))
				.andExpect(jsonPath("$.orcamentos[1].substituidoEm", notNullValue()))
				.andExpect(jsonPath("$.orcamentos[1].canalDecisao").value("BALCAO"));

		decidir(os, v1, "aprovar", 7, "BALCAO", null).andExpect(status().isConflict());
	}

	@Test
	void novaVersaoDepoisDaRecusa() throws Exception {
		long os = enviado();
		decidir(os, orcamentoAtual(os), "recusar", 4, "MENSAGEM", "Caro");
		rascunho(os, 5, ITENS);

		enviar(os, 6, "Cliente pediu desconto").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_APROVACAO"))
				.andExpect(jsonPath("$.resultado", nullValue()))
				.andExpect(jsonPath("$.orcamentos[*].status", contains("ENVIADO", "RECUSADO")));
	}

	@Test
	void duasAprovacoesSimultaneasUmaAplicaEAOutraEhIdempotente() throws Exception {
		long os = enviado();
		long orcamento = orcamentoAtual(os);
		UsuarioAutenticado usuario = ordens.usuarioDaSessao(dono);

		List<String> resultados = ApiDaOs.emParalelo(2, () -> {
			service.aprovar(usuario, os, orcamento, 4, CanalDecisao.BALCAO);
			return "ok";
		});

		assertThat(resultados).containsExactly("ok", "ok");
		assertThat(transicoesPara(os, "EM_REPARO")).isEqualTo(1);
	}

	@Test
	void aprovacaoERecusaSimultaneasUmaVence() throws Exception {
		long os = enviado();
		long orcamento = orcamentoAtual(os);
		UsuarioAutenticado usuario = ordens.usuarioDaSessao(dono);
		AtomicInteger tarefa = new AtomicInteger();

		List<String> resultados = ApiDaOs.emParalelo(2, () -> {
			try {
				if (tarefa.getAndIncrement() == 0) {
					service.aprovar(usuario, os, orcamento, 4, CanalDecisao.BALCAO);
				}
				else {
					service.recusar(usuario, os, orcamento, 4, CanalDecisao.BALCAO, null);
				}
				return "ok";
			}
			catch (ResponseStatusException erro) {
				return String.valueOf(erro.getStatusCode().value());
			}
		});

		assertThat(resultados).containsExactlyInAnyOrder("ok", "409");
		assertThat(jdbc.queryForObject("select count(*) from historico_os where ordem_servico_id = ?",
				Integer.class, os)).isEqualTo(4);
	}

	@Test
	void orcamentoDeOutraEmpresaRespondeNaoEncontrado() throws Exception {
		long os = enviado();
		long orcamento = orcamentoAtual(os);
		MockHttpSession outra = api.novaEmpresa();

		mvc.perform(put("/api/ordens/{id}/orcamento/rascunho", os).session(outra).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 4, "itens": %s}""".formatted(ITENS)))
				.andExpect(status().isNotFound());
		mvc.perform(post("/api/ordens/{id}/orcamento/{orcamento}/aprovar", os, orcamento).session(outra)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 4, "canal": "BALCAO"}"""))
				.andExpect(status().isNotFound());
		long osDaOutra = ordens.idDe(ordens.abrir(outra, ordens.novoEquipamento(outra), ""));
		mvc.perform(post("/api/ordens/{id}/orcamento/{orcamento}/aprovar", osDaOutra, orcamento).session(outra)
				.with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 0, "canal": "BALCAO"}"""))
				.andExpect(status().isNotFound());
	}

	/** OS em diagnóstico, com diagnóstico registrado: versão 2. */
	private long emDiagnosticoComDiagnostico() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		ordens.acao(dono, os, "iniciar-diagnostico", 0).andExpect(status().isOk());
		ordens.diagnostico(dono, os, 1, "Tela quebrada").andExpect(status().isOk());
		return os;
	}

	/** OS aguardando aprovação da versão 1: versão 4. */
	private long enviado() throws Exception {
		long os = emDiagnosticoComDiagnostico();
		rascunho(os, 2, ITENS).andExpect(status().isOk());
		enviar(os, 3, null).andExpect(status().isOk());
		return os;
	}

	private long orcamentoAtual(long os) {
		return jdbc.queryForObject("select max(id) from orcamento where ordem_servico_id = ?", Long.class, os);
	}

	private int transicoesPara(long os, String status) {
		return jdbc.queryForObject("select count(*) from historico_os where ordem_servico_id = ? and status_novo = ?",
				Integer.class, os, status);
	}

	private ResultActions rascunho(long os, int versao, String itens) throws Exception {
		return mvc.perform(put("/api/ordens/{id}/orcamento/rascunho", os).session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "itens": %s}""".formatted(versao, itens)));
	}

	private ResultActions enviar(long os, int versao, String observacao) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/orcamento/enviar", os).session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "observacao": %s}""".formatted(versao, json(observacao))));
	}

	private ResultActions decidir(long os, long orcamento, String decisao, int versao, String canal, String motivo)
			throws Exception {
		return mvc.perform(post("/api/ordens/{id}/orcamento/{orcamento}/{decisao}", os, orcamento, decisao)
				.session(dono).with(comoNavegador()).contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "canal": "%s", "motivo": %s}""".formatted(versao, canal, json(motivo))));
	}

	private static String json(String texto) {
		return texto == null ? "null" : "\"" + texto + "\"";
	}

}
