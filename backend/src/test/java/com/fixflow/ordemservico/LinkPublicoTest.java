package com.fixflow.ordemservico;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;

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
class LinkPublicoTest {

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
	}

	@Test
	void clienteAcompanhaPeloLinkSemDadosPessoais() throws Exception {
		long os = ordens.osReparada(dono);
		String token = gerar(os, 6);

		consultar(token).andExpect(status().isOk())
				.andExpect(jsonPath("$.loja").isNotEmpty())
				.andExpect(jsonPath("$.numero").value(1))
				.andExpect(jsonPath("$.marca").value("Apple"))
				.andExpect(jsonPath("$.modelo").value("iPhone 12"))
				.andExpect(jsonPath("$.status").value("AGUARDANDO_RETIRADA"))
				.andExpect(jsonPath("$.resultado").value("REPARADO"))
				.andExpect(jsonPath("$.orcamento.status").value("APROVADO"))
				.andExpect(jsonPath("$.orcamento.itens[0].descricao").value("Tela"))
				.andExpect(jsonPath("$.orcamento.total").value(300.00))
				.andExpect(content().string(not(containsString("Maria"))))
				.andExpect(content().string(not(containsString("988887777"))))
				.andExpect(content().string(not(containsString("Tela quebrada"))))
				.andExpect(content().string(not(containsString("\"id\""))));
	}

	@Test
	void oBancoGuardaSoOHashEALojaVeAValidade() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		String token = gerar(os, 0);

		byte[] guardado = jdbc.queryForObject("select token_hash from acesso_publico where ordem_servico_id = ?",
				byte[].class, os);
		assertThat(guardado).isEqualTo(MessageDigest.getInstance("SHA-256")
				.digest(token.getBytes(StandardCharsets.UTF_8)));
		assertThat(token).matches("[A-Za-z0-9_-]{43}");
		OffsetDateTime criado = jdbc.queryForObject("select criado_em from acesso_publico where ordem_servico_id = ?",
				OffsetDateTime.class, os);
		OffsetDateTime expira = jdbc.queryForObject("select expira_em from acesso_publico where ordem_servico_id = ?",
				OffsetDateTime.class, os);
		assertThat(Duration.between(criado, expira)).isEqualTo(Duration.ofDays(30));

		mvc.perform(get("/api/ordens/{id}", os).session(dono))
				.andExpect(jsonPath("$.linkPublico.expiraEm").isNotEmpty())
				.andExpect(jsonPath("$.versao").value(1))
				.andExpect(content().string(not(containsString(token))));
	}

	@Test
	void tokenInvalidoVencidoOuRevogadoRecebemOMesmo404() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		String revogado = gerar(os, 0);
		revogar(os, 1).andExpect(status().isOk()).andExpect(jsonPath("$.linkPublico").value(nullValue()))
				.andExpect(jsonPath("$.versao").value(2));
		String vencido = gerar(os, 2);
		jdbc.update("""
				update acesso_publico set criado_em = ?, expira_em = ?
				where revogado_em is null and ordem_servico_id = ?""",
				OffsetDateTime.now().minusDays(31), OffsetDateTime.now().minusSeconds(1), os);

		String esperado = consultar("nao-existe").andExpect(status().isNotFound())
				.andReturn().getResponse().getContentAsString();
		assertThat(consultar(revogado).andExpect(status().isNotFound()).andReturn().getResponse()
				.getContentAsString()).isEqualTo(esperado);
		assertThat(consultar(vencido).andExpect(status().isNotFound()).andReturn().getResponse()
				.getContentAsString()).isEqualTo(esperado);
		mvc.perform(get("/api/ordens/{id}", os).session(dono)).andExpect(jsonPath("$.linkPublico").value(nullValue()));
	}

	@Test
	void novoLinkRevogaOAnterior() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		String primeiro = gerar(os, 0);
		String segundo = gerar(os, 1);

		consultar(primeiro).andExpect(status().isNotFound());
		consultar(segundo).andExpect(status().isOk());
	}

	@Test
	void entregaECancelamentoRevogam() throws Exception {
		long entregue = ordens.osReparada(dono);
		String doEntregue = gerar(entregue, 6);
		ordens.acao(dono, entregue, "entregar", 7).andExpect(status().isOk());

		long cancelada = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		String doCancelado = gerar(cancelada, 0);
		ordens.cancelar(dono, cancelada, 1, "Desistiu").andExpect(status().isOk());

		consultar(doEntregue).andExpect(status().isNotFound());
		consultar(doCancelado).andExpect(status().isNotFound());
		gerarResposta(cancelada, 2).andExpect(status().isConflict());
	}

	@Test
	void revogarSemLinkNaoMudaAVersao() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		revogar(os, 0).andExpect(status().isOk()).andExpect(jsonPath("$.versao").value(0));
	}

	@Test
	void versaoDesatualizadaEOsDeOutraEmpresa() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));

		gerarResposta(os, 5).andExpect(status().isConflict());
		mvc.perform(post("/api/ordens/{id}/link", os).session(api.novaEmpresa()).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": 0}""")).andExpect(status().isNotFound());
	}

	@Test
	void consultaPublicaNaoPedeLogin() throws Exception {
		long os = ordens.idDe(ordens.abrir(dono, ordens.novoEquipamento(dono), ""));
		String token = gerar(os, 0);

		consultar(token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECEBIDA"));
	}

	@Test
	void consultasPublicasSaoLimitadasPorIp() throws Exception {
		for (int i = 0; i < 60; i++) {
			consultarDe("10.9.9.9", "qualquer").andExpect(status().isNotFound());
		}
		consultarDe("10.9.9.9", "qualquer").andExpect(status().isTooManyRequests());
		consultarDe("10.9.9.8", "qualquer").andExpect(status().isNotFound());
	}

	@Test
	void caminhoCodificadoTambemContaNoLimite() throws Exception {
		for (int i = 0; i < 60; i++) {
			consultarDe("10.9.9.7", "qualquer").andExpect(status().isNotFound());
		}
		mvc.perform(get(URI.create("/api/%70ublico/os/qualquer")).with(request -> {
			request.setRemoteAddr("10.9.9.7");
			return request;
		})).andExpect(status().isTooManyRequests());
	}

	private String gerar(long os, int versao) throws Exception {
		String corpo = gerarResposta(os, versao).andExpect(status().isOk())
				.andExpect(jsonPath("$.os.versao").value(versao + 1))
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(corpo, "$.token");
	}

	private ResultActions gerarResposta(long os, int versao) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/link", os).session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d}""".formatted(versao)));
	}

	private ResultActions revogar(long os, int versao) throws Exception {
		return mvc.perform(post("/api/ordens/{id}/link/revogar", os).session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"versao": %d}""".formatted(versao)));
	}

	private ResultActions consultar(String token) throws Exception {
		return mvc.perform(get("/api/publico/os/{token}", token));
	}

	private ResultActions consultarDe(String ip, String token) throws Exception {
		return mvc.perform(get("/api/publico/os/{token}", token).with(request -> {
			request.setRemoteAddr(ip);
			return request;
		}));
	}

}
