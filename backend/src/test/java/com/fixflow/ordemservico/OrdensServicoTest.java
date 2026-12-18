package com.fixflow.ordemservico;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.ApiDeTeste;
import com.fixflow.TesteIntegracao;
import com.fixflow.ordemservico.OrdemServico.EntradaDoAparelho;
import com.fixflow.seguranca.UsuarioAutenticado;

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

	ApiDaOs ordens;

	@BeforeEach
	void prepararApi() {
		ordens = new ApiDaOs(mvc, jdbc);
	}

	@Test
	void abreOsRecebidaComNumeroDaLojaEHistoricoDeCriacao() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long equipamento = ordens.novoEquipamento(dono);

		ordens.abrir(dono, equipamento, """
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
		ordens.abrir(dono, equipamento, "").andExpect(jsonPath("$.numero").value(2));
	}

	@Test
	void cadaEmpresaTemSuaPropriaNumeracao() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();

		ordens.abrir(donoA, ordens.novoEquipamento(donoA), "").andExpect(jsonPath("$.numero").value(1));
		ordens.abrir(donoA, ordens.novoEquipamento(donoA), "").andExpect(jsonPath("$.numero").value(2));
		ordens.abrir(donoB, ordens.novoEquipamento(donoB), "").andExpect(jsonPath("$.numero").value(1));
	}

	@Test
	void falhaDepoisDeReservarONumeroNaoDeixaBuraco() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long equipamento = ordens.novoEquipamento(dono);
		UsuarioAutenticado usuario = ordens.usuarioDaSessao(dono);

		// Texto só com espaços passa direto pelo service e é recusado pelo CHECK, depois do contador.
		assertThatThrownBy(() -> service.abrir(usuario, equipamento, null,
				new EntradaDoAparelho("   ", "Riscos", null, null), null))
				.isInstanceOf(DataIntegrityViolationException.class);

		ordens.abrir(dono, equipamento, "").andExpect(jsonPath("$.numero").value(1));
	}

	@Test
	void aberturasSimultaneasNumeramDeUmANSemRepetir() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long equipamento = ordens.novoEquipamento(dono);
		UsuarioAutenticado usuario = ordens.usuarioDaSessao(dono);
		int quantidade = 12;

		List<Long> numeros = ApiDaOs.emParalelo(quantidade, () -> service.abrir(usuario, equipamento, null,
				new EntradaDoAparelho("Não liga", "Riscos", null, null), null).getNumero());

		assertThat(numeros).containsExactlyInAnyOrder(
				LongStream.rangeClosed(1, quantidade).boxed().toArray(Long[]::new));
	}

	@Test
	void fluxoAteSemConsertoComHistoricoEVersao() throws Exception {
		MockHttpSession funcionario = api.novoFuncionario(api.novaEmpresa());
		long os = ordens.idDe(ordens.abrir(funcionario, ordens.novoEquipamento(funcionario), ""));

		ordens.acao(funcionario, os, "iniciar-diagnostico", 0).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("EM_DIAGNOSTICO"))
				.andExpect(jsonPath("$.versao").value(1));
		ordens.diagnostico(funcionario, os, 1, "Placa oxidada, sem reparo viável").andExpect(status().isOk())
				.andExpect(jsonPath("$.versao").value(2));
		ordens.acao(funcionario, os, "concluir-sem-conserto", 2).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AGUARDANDO_RETIRADA"))
				.andExpect(jsonPath("$.resultado").value("SEM_CONSERTO"))
				.andExpect(jsonPath("$.historico[*].statusNovo",
						contains("RECEBIDA", "EM_DIAGNOSTICO", "AGUARDANDO_RETIRADA")));
	}

	@Test
	void naoPulaODiagnostico() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		ordens.acao(dono, os, "concluir-sem-conserto", 0).andExpect(status().isConflict());
	}

	@Test
	void semConsertoExigeDiagnostico() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		ordens.acao(dono, os, "iniciar-diagnostico", 0).andExpect(status().isOk());

		ordens.acao(dono, os, "concluir-sem-conserto", 1).andExpect(status().isConflict());
	}

	@Test
	void versaoDesatualizadaRecebe409ENadaMuda() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		ordens.acao(dono, os, "iniciar-diagnostico", 0).andExpect(status().isOk());

		ordens.diagnostico(dono, os, 0, "Tela quebrada").andExpect(status().isConflict());

		mvc.perform(get("/api/ordens/{id}", os).session(dono))
				.andExpect(jsonPath("$.diagnostico", nullValue()))
				.andExpect(jsonPath("$.versao").value(1));
	}

	@Test
	void diagnosticoRepetidoNaoIncrementaAVersao() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		ordens.diagnostico(dono, os, 0, "Tela quebrada").andExpect(jsonPath("$.versao").value(1));
		ordens.diagnostico(dono, os, 1, "Tela quebrada").andExpect(jsonPath("$.versao").value(1));
	}

	@Test
	void duasAcoesSimultaneasComAMesmaVersaoUmaVence() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		UsuarioAutenticado usuario = ordens.usuarioDaSessao(dono);

		List<String> resultados = ApiDaOs.emParalelo(2, () -> {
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
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		ordens.cancelar(funcionario, os, 0, "Cliente desistiu").andExpect(status().isForbidden());
		ordens.cancelar(dono, os, 0, "  ").andExpect(status().isBadRequest());
		ordens.cancelar(dono, os, 0, "Cliente desistiu").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELADA"))
				.andExpect(jsonPath("$.historico[1].observacao").value("Cliente desistiu"));

		ordens.acao(dono, os, "iniciar-diagnostico", 1).andExpect(status().isConflict());
		ordens.diagnostico(dono, os, 1, "Tarde demais").andExpect(status().isConflict());
	}

	@Test
	void naoCancelaQuemEstaAguardandoRetirada() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		ordens.acao(dono, os, "iniciar-diagnostico", 0);
		ordens.diagnostico(dono, os, 1, "Placa");
		ordens.acao(dono, os, "concluir-sem-conserto", 2).andExpect(status().isOk());

		ordens.cancelar(dono, os, 3, "Engano").andExpect(status().isConflict());
	}

	@Test
	void filaMostraSoAsAbertasDaEmpresa() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		long equipamento = ordens.novoEquipamento(donoA);
		ordens.idDe(ordens.abrir(donoA, equipamento, ""));
		long cancelada = ordens.idDe(ordens.abrir(donoA, equipamento, ""));
		ordens.cancelar(donoA, cancelada, 0, "Duplicada").andExpect(status().isOk());
		ordens.abrir(donoB, ordens.novoEquipamento(donoB), "");

		mvc.perform(get("/api/ordens").session(donoA))
				.andExpect(jsonPath("$[*].numero", contains(1)))
				.andExpect(jsonPath("$[0].clienteNome").value("Maria Souza"));
	}

	@Test
	void osDeOutraEmpresaRespondeNaoEncontrada() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		long equipamentoDeA = ordens.novoEquipamento(donoA);
		long os = ordens.idDe(ordens.abrir(donoA, equipamentoDeA, ""));

		mvc.perform(get("/api/ordens/{id}", os).session(donoB)).andExpect(status().isNotFound());
		ordens.acao(donoB, os, "iniciar-diagnostico", 0).andExpect(status().isNotFound());
		ordens.diagnostico(donoB, os, 0, "Invasão").andExpect(status().isNotFound());
		ordens.cancelar(donoB, os, 0, "Invasão").andExpect(status().isNotFound());
		ordens.abrir(donoB, equipamentoDeA, "").andExpect(status().isNotFound());
	}

}
