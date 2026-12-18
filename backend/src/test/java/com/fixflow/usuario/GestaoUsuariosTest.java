package com.fixflow.usuario;

import static com.fixflow.ApiDeTeste.comoNavegador;
import static com.fixflow.ApiDeTeste.emailNovo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import com.jayway.jsonpath.JsonPath;

@TesteIntegracao
class GestaoUsuariosTest {

	private static final String NOVA_SENHA = "senha-propria-789";

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	GestaoUsuariosService gestaoUsuarios;

	@Test
	void funcionarioCriadoEntraComSenhaProvisoriaETemDeTrocarAntesDeUsar() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		String email = emailNovo();

		String resposta = criar(dono, email, "FUNCIONARIO")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.usuario.papel").value("FUNCIONARIO"))
				.andExpect(jsonPath("$.usuario.deveTrocarSenha").value(true))
				.andReturn().getResponse().getContentAsString();
		String senhaProvisoria = JsonPath.read(resposta, "$.senhaProvisoria");
		assertThat(senhaProvisoria).hasSize(12);

		MockHttpSession funcionario = api.login(email, senhaProvisoria);
		mvc.perform(get("/api/usuarios").session(funcionario)).andExpect(status().isForbidden());

		api.trocarSenha(funcionario, senhaProvisoria, NOVA_SENHA).andExpect(status().isNoContent());
		mvc.perform(get("/api/auth/eu").session(funcionario))
				.andExpect(jsonPath("$.deveTrocarSenha").value(false));
	}

	@Test
	void funcionarioNaoGerenciaUsuarios() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		MockHttpSession funcionario = entrar(criarComSenha(dono, emailNovo(), "FUNCIONARIO"));

		mvc.perform(get("/api/usuarios").session(funcionario)).andExpect(status().isForbidden());
		criar(funcionario, emailNovo(), "FUNCIONARIO").andExpect(status().isForbidden());
	}

	@Test
	void criacaoRecusaEmailJaUsadoEmQualquerEmpresa() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		String email = emailNovo();
		criar(donoA, email, "FUNCIONARIO").andExpect(status().isCreated());

		criar(donoB, email.toUpperCase(), "FUNCIONARIO").andExpect(status().isConflict());
	}

	@Test
	void usuariosDeOutraEmpresaNaoAparecemERespondem404() throws Exception {
		MockHttpSession donoA = api.novaEmpresa();
		MockHttpSession donoB = api.novaEmpresa();
		long funcionarioDeA = criarComSenha(donoA, emailNovo(), "FUNCIONARIO").id();

		mvc.perform(get("/api/usuarios").session(donoB))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		acao(donoB, funcionarioDeA, "desativar").andExpect(status().isNotFound());
		acao(donoB, funcionarioDeA, "reativar").andExpect(status().isNotFound());
		acao(donoB, funcionarioDeA, "senha-provisoria").andExpect(status().isNotFound());
		mudarPapel(donoB, funcionarioDeA, "DONO").andExpect(status().isNotFound());
	}

	@Test
	void desativarDerrubaASessaoEReativarNaoARessuscita() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		Criado criado = criarComSenha(dono, emailNovo(), "FUNCIONARIO");
		MockHttpSession funcionario = entrar(criado);

		acao(dono, criado.id(), "desativar")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ativo").value(false));
		mvc.perform(get("/api/auth/eu").session(funcionario)).andExpect(status().isUnauthorized());
		api.tentarLogin(criado.email(), NOVA_SENHA).andExpect(status().isUnauthorized());

		acao(dono, criado.id(), "reativar").andExpect(jsonPath("$.ativo").value(true));
		mvc.perform(get("/api/auth/eu").session(funcionario)).andExpect(status().isUnauthorized());
		api.login(criado.email(), NOVA_SENHA);
	}

	@Test
	void desativarDuasVezesNaoDerrubaSessaoNova() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		Criado criado = criarComSenha(dono, emailNovo(), "FUNCIONARIO");
		acao(dono, criado.id(), "desativar").andExpect(status().isOk());
		int versao = versaoSessao(criado.id());

		acao(dono, criado.id(), "desativar").andExpect(status().isOk());

		assertThat(versaoSessao(criado.id())).isEqualTo(versao);
	}

	@Test
	void senhaProvisoriaNovaDerrubaAsSessoesEExigeTroca() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		Criado criado = criarComSenha(dono, emailNovo(), "FUNCIONARIO");
		MockHttpSession funcionario = entrar(criado);

		String resposta = acao(dono, criado.id(), "senha-provisoria")
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		String senhaProvisoria = JsonPath.read(resposta, "$.senhaProvisoria");

		mvc.perform(get("/api/auth/eu").session(funcionario)).andExpect(status().isUnauthorized());
		api.tentarLogin(criado.email(), NOVA_SENHA).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/auth/eu").session(api.login(criado.email(), senhaProvisoria)))
				.andExpect(jsonPath("$.deveTrocarSenha").value(true));
	}

	@Test
	void donoNaoRedefineAPropriaSenha() throws Exception {
		MockHttpSession dono = api.novaEmpresa();

		acao(dono, idDaSessao(dono), "senha-provisoria").andExpect(status().isBadRequest());
	}

	@Test
	void funcionarioPromovidoADonoPassaAGerenciarUsuarios() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		Criado criado = criarComSenha(dono, emailNovo(), "FUNCIONARIO");
		MockHttpSession promovido = entrar(criado);

		mudarPapel(dono, criado.id(), "DONO").andExpect(jsonPath("$.papel").value("DONO"));

		mvc.perform(get("/api/usuarios").session(promovido))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void ultimoDonoAtivoNaoPodeSerDesativadoNemRebaixado() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long donoId = idDaSessao(dono);

		acao(dono, donoId, "desativar").andExpect(status().isConflict());
		mudarPapel(dono, donoId, "FUNCIONARIO").andExpect(status().isConflict());

		long segundoDono = criarComSenha(dono, emailNovo(), "DONO").id();
		acao(dono, segundoDono, "desativar").andExpect(status().isOk());
		acao(dono, donoId, "desativar").andExpect(status().isConflict());

		acao(dono, segundoDono, "reativar").andExpect(status().isOk());
		mudarPapel(dono, donoId, "FUNCIONARIO").andExpect(status().isOk());
	}

	@Test
	void doisDonosQueSeDesativamAoMesmoTempoNaoDeixamAEmpresaSemDono() throws Exception {
		MockHttpSession dono = api.novaEmpresa();
		long donoA = idDaSessao(dono);
		long donoB = criarComSenha(dono, emailNovo(), "DONO").id();
		long empresaId = jdbc.queryForObject("select empresa_id from usuario where id = ?", Long.class, donoA);

		CountDownLatch largada = new CountDownLatch(1);
		Callable<Boolean> desativaA = () -> desativouAposLargada(largada, empresaId, donoA);
		Callable<Boolean> desativaB = () -> desativouAposLargada(largada, empresaId, donoB);
		try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
			Future<Boolean> a = threads.submit(desativaA);
			Future<Boolean> b = threads.submit(desativaB);
			largada.countDown();
			assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(true, false);
		}

		assertThat(gestaoUsuarios.listar(empresaId).stream()
				.filter(u -> u.getPapel() == Papel.DONO && u.isAtivo())).hasSize(1);
	}

	private boolean desativouAposLargada(CountDownLatch largada, long empresaId, long usuarioId) throws Exception {
		largada.await();
		try {
			gestaoUsuarios.desativar(empresaId, usuarioId);
			return true;
		}
		catch (ResponseStatusException conflito) {
			return false;
		}
	}

	private ResultActions criar(MockHttpSession sessao, String email, String papel) throws Exception {
		return mvc.perform(post("/api/usuarios").session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nome": "Pessoa Teste", "email": "%s", "papel": "%s"}""".formatted(email, papel)));
	}

	private Criado criarComSenha(MockHttpSession dono, String email, String papel) throws Exception {
		String resposta = criar(dono, email, papel).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		Number id = JsonPath.read(resposta, "$.usuario.id");
		return new Criado(id.longValue(), email, JsonPath.read(resposta, "$.senhaProvisoria"));
	}

	/** Primeiro acesso: entra com a senha provisória e a troca por NOVA_SENHA. */
	private MockHttpSession entrar(Criado criado) throws Exception {
		MockHttpSession sessao = api.login(criado.email(), criado.senhaProvisoria());
		api.trocarSenha(sessao, criado.senhaProvisoria(), NOVA_SENHA).andExpect(status().isNoContent());
		return sessao;
	}

	private ResultActions acao(MockHttpSession sessao, long usuarioId, String acao) throws Exception {
		return mvc.perform(post("/api/usuarios/{id}/{acao}", usuarioId, acao).session(sessao).with(comoNavegador()));
	}

	private ResultActions mudarPapel(MockHttpSession sessao, long usuarioId, String papel) throws Exception {
		return mvc.perform(put("/api/usuarios/{id}/papel", usuarioId).session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"papel": "%s"}""".formatted(papel)));
	}

	private long idDaSessao(MockHttpSession sessao) throws Exception {
		String eu = mvc.perform(get("/api/auth/eu").session(sessao)).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(eu, "$.id")).longValue();
	}

	private int versaoSessao(long usuarioId) {
		return jdbc.queryForObject("select versao_sessao from usuario where id = ?", Integer.class, usuarioId);
	}

	private record Criado(long id, String email, String senhaProvisoria) {
	}

}
