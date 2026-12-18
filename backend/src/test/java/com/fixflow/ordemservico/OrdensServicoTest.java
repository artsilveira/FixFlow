package com.fixflow.ordemservico;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.ApiDeTeste;
import com.fixflow.TesteIntegracao;
import com.fixflow.ordemservico.OrdemServico.EntradaDoAparelho;
import com.fixflow.seguranca.UsuarioAutenticado;
import com.fixflow.usuario.Papel;
import com.jayway.jsonpath.JsonPath;

@TesteIntegracao
class OrdensServicoTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	OrdemServicoService service;

	@Test
	void abreOsRecebidaComNumeroDaLojaEHistoricoDeCriacao() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long equipamento = novoEquipamento(dono);

		abrir(dono, equipamento, """
				, "acessorios": " Capinha ", "previsaoEntrega": "2026-12-20", "observacao": "Cliente com pressa\"""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.numero").value(1))
				.andExpect(jsonPath("$.status").value("RECEBIDA"))
				.andExpect(jsonPath("$.acessorios").value("Capinha"))
				.andExpect(jsonPath("$.previsaoEntrega").value("2026-12-20"))
				.andExpect(jsonPath("$.versao").value(0))
				.andExpect(jsonPath("$.aparelho.modelo").value("iPhone 12"))
				.andExpect(jsonPath("$.aparelho.clienteNome").value("Maria Souza"))
				.andExpect(jsonPath("$.historico", hasSize(1)))
				.andExpect(jsonPath("$.historico[0].statusAnterior", nullValue()))
				.andExpect(jsonPath("$.historico[0].statusNovo").value("RECEBIDA"))
				.andExpect(jsonPath("$.historico[0].observacao").value("Cliente com pressa"))
				.andExpect(jsonPath("$.historico[0].usuarioNome").value("Dona Teste"));
		abrir(dono, equipamento, "").andExpect(jsonPath("$.numero").value(2));
	}

	@Test
	void cadaEmpresaTemSuaPropriaNumeracao() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();

		abrir(donoA, novoEquipamento(donoA), "").andExpect(jsonPath("$.numero").value(1));
		abrir(donoA, novoEquipamento(donoA), "").andExpect(jsonPath("$.numero").value(2));
		abrir(donoB, novoEquipamento(donoB), "").andExpect(jsonPath("$.numero").value(1));
	}

	@Test
	void falhaDepoisDeReservarONumeroNaoDeixaBuraco() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long equipamento = novoEquipamento(dono);
		UsuarioAutenticado usuario = usuarioDaSessao(dono);

		// Texto só com espaços passa direto pelo service e é recusado pelo CHECK, depois do contador.
		assertThatThrownBy(() -> service.abrir(usuario, equipamento,
				new EntradaDoAparelho("   ", "Riscos", null, null), null))
				.isInstanceOf(DataIntegrityViolationException.class);

		abrir(dono, equipamento, "").andExpect(jsonPath("$.numero").value(1));
	}

	@Test
	void aberturasSimultaneasNumeramDeUmANSemRepetir() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long equipamento = novoEquipamento(dono);
		UsuarioAutenticado usuario = usuarioDaSessao(dono);
		int quantidade = 12;

		List<Long> numeros = emParalelo(quantidade, () -> service.abrir(usuario, equipamento,
				new EntradaDoAparelho("Não liga", "Riscos", null, null), null).getNumero());

		assertThat(numeros).containsExactlyInAnyOrder(
				LongStream.rangeClosed(1, quantidade).boxed().toArray(Long[]::new));
	}

	@Test
	void fluxoAteSemConsertoComHistoricoEVersao() throws Exception {
		MockHttpSession funcionario = api.novoFuncionario(api.novaEmpresa());
		long os = idDe(abrir(funcionario, novoEquipamento(funcionario), ""));

		acao(funcionario, os, "iniciar-diagnostico", 0).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("EM_DIAGNOSTICO"))
				.andExpect(jsonPath("$.versao").value(1));
		diagnostico(funcionario, os, 1, "Placa oxidada, sem reparo viável").andExpect(status().isOk())
				.andExpect(jsonPath("$.versao").value(2));
		acao(funcionario, os, "concluir-sem-conserto", 2).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_RETIRADA"))
				.andExpect(jsonPath("$.resultado").value("SEM_CONSERTO"))
				.andExpect(jsonPath("$.historico[*].statusNovo",
						contains("RECEBIDA", "EM_DIAGNOSTICO", "AGUARDANDO_RETIRADA")));
	}

	@Test
	void naoPulaODiagnostico() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));

		acao(dono, os, "concluir-sem-conserto", 0).andExpect(status().isConflict());
	}

	@Test
	void semConsertoExigeDiagnostico() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));
		acao(dono, os, "iniciar-diagnostico", 0).andExpect(status().isOk());

		acao(dono, os, "concluir-sem-conserto", 1).andExpect(status().isConflict());
	}

	@Test
	void versaoDesatualizadaRecebe409ENadaMuda() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));
		acao(dono, os, "iniciar-diagnostico", 0).andExpect(status().isOk());

		diagnostico(dono, os, 0, "Tela quebrada").andExpect(status().isConflict());

		mvc.perform(get("/api/ordens/{id}", os).session(dono))
				.andExpect(jsonPath("$.diagnostico", nullValue()))
				.andExpect(jsonPath("$.versao").value(1));
	}

	@Test
	void diagnosticoRepetidoNaoIncrementaAVersao() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));

		diagnostico(dono, os, 0, "Tela quebrada").andExpect(jsonPath("$.versao").value(1));
		diagnostico(dono, os, 1, "Tela quebrada").andExpect(jsonPath("$.versao").value(1));
	}

	@Test
	void duasAcoesSimultaneasComAMesmaVersaoUmaVence() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));
		UsuarioAutenticado usuario = usuarioDaSessao(dono);

		List<String> resultados = emParalelo(2, () -> {
			try {
				service.iniciarDiagnostico(usuario, os, 0, null);
				return "ok";
			}
			catch (ResponseStatusException erro) {
				return String.valueOf(erro.getStatusCode().value());
			}
		});

		assertThat(resultados).containsExactlyInAnyOrder("ok", "409");
		assertThat(jdbc.queryForObject("select count(*) from historico_os where ordem_servico_id = ?",
				Integer.class, os)).isEqualTo(2);
	}

	@Test
	void soODonoCancelaEComMotivo() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		MockHttpSession funcionario = api.novoFuncionario(dono);
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));

		cancelar(funcionario, os, 0, "Cliente desistiu").andExpect(status().isForbidden());
		cancelar(dono, os, 0, "  ").andExpect(status().isBadRequest());
		cancelar(dono, os, 0, "Cliente desistiu").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELADA"))
				.andExpect(jsonPath("$.historico[1].observacao").value("Cliente desistiu"));

		acao(dono, os, "iniciar-diagnostico", 1).andExpect(status().isConflict());
		diagnostico(dono, os, 1, "Tarde demais").andExpect(status().isConflict());
	}

	@Test
	void naoCancelaQuemEstaAguardandoRetirada() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = idDe(abrir(dono, novoEquipamento(dono), ""));
		acao(dono, os, "iniciar-diagnostico", 0);
		diagnostico(dono, os, 1, "Placa");
		acao(dono, os, "concluir-sem-conserto", 2).andExpect(status().isOk());

		cancelar(dono, os, 3, "Engano").andExpect(status().isConflict());
	}

	@Test
	void filaMostraSoAsAbertasDaEmpresa() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		long equipamento = novoEquipamento(donoA);
		idDe(abrir(donoA, equipamento, ""));
		long cancelada = idDe(abrir(donoA, equipamento, ""));
		cancelar(donoA, cancelada, 0, "Duplicada").andExpect(status().isOk());
		abrir(donoB, novoEquipamento(donoB), "");

		mvc.perform(get("/api/ordens").session(donoA))
				.andExpect(jsonPath("$[*].numero", contains(1)))
				.andExpect(jsonPath("$[0].clienteNome").value("Maria Souza"));
	}

	@Test
	void osDeOutraEmpresaRespondeNaoEncontrada() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		long equipamentoDeA = novoEquipamento(donoA);
		long os = idDe(abrir(donoA, equipamentoDeA, ""));

		mvc.perform(get("/api/ordens/{id}", os).session(donoB)).andExpect(status().isNotFound());
		acao(donoB, os, "iniciar-diagnostico", 0).andExpect(status().isNotFound());
		diagnostico(donoB, os, 0, "Invasão").andExpect(status().isNotFound());
		cancelar(donoB, os, 0, "Invasão").andExpect(status().isNotFound());
		abrir(donoB, equipamentoDeA, "").andExpect(status().isNotFound());
	}

	private long novoEquipamento(MockHttpSession sessao) throws Exception {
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
	private ResultActions abrir(MockHttpSession sessao, long equipamentoId, String extras) throws Exception {
		return mvc.perform(post("/api/ordens").session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"equipamentoId": %d, "defeitoRelatado": "Não liga", "estadoEntrada": "Riscos na tampa"%s}"""
						.formatted(equipamentoId, extras)));
	}

	private ResultActions acao(MockHttpSession sessao, long os, String acao, int versao) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/{acao}", os, acao).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d}""".formatted(versao)));
	}

	private ResultActions diagnostico(MockHttpSession sessao, long os, int versao, String texto) throws Exception {
		return mvc.perform(put("/api/ordens/{id}/diagnostico", os).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "diagnostico": "%s"}""".formatted(versao, texto)));
	}

	private ResultActions cancelar(MockHttpSession sessao, long os, int versao, String motivo) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/cancelar", os).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d, "motivo": "%s"}""".formatted(versao, motivo)));
	}

	private long idDe(ResultActions resposta) throws Exception {
		String corpo = resposta.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(corpo, "$.id")).longValue();
	}

	private UsuarioAutenticado usuarioDaSessao(MockHttpSession sessao) throws Exception {
		String eu = mvc.perform(get("/api/auth/eu").session(sessao)).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(eu, "$.id")).longValue();
		long empresaId = jdbc.queryForObject("select empresa_id from usuario where id = ?", Long.class, id);
		return new UsuarioAutenticado(id, empresaId, JsonPath.read(eu, "$.nome"), JsonPath.read(eu, "$.email"),
				Papel.valueOf(JsonPath.read(eu, "$.papel")), false);
	}

	/** Dispara as tarefas juntas, depois de todas estarem prontas, e devolve os resultados. */
	private static <T> List<T> emParalelo(int quantidade, Callable<T> tarefa) throws Exception {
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

}
