package com.fixflow.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.fixflow.TesteIntegracao;

import jakarta.servlet.http.Cookie;

/**
 * Cadastro, login, sessão e troca de senha, de ponta a ponta: HTTP, Spring
 * Security e PostgreSQL reais. Cada teste usa um e-mail novo, então os dados de
 * um teste não interferem nos outros.
 */
@TesteIntegracao
class AutenticacaoTest {

	private static final String SENHA = "senha-forte-123";

	private static final String TOKEN_CSRF = "token-csrf-de-teste";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	// Cadastro

	@Test
	void cadastroCriaEmpresaEDonoComEmailNormalizadoESenhaComHash() throws Exception {
		String email = emailNovo();

		cadastrar(email.toUpperCase(), null).andExpect(status().isCreated());

		Map<String, Object> dono = jdbc.queryForMap("""
				select u.email, u.senha_hash, u.papel, e.fuso_horario
				from usuario u join empresa e on e.id = u.empresa_id
				where u.email = ?""", email);
		assertThat(dono.get("papel")).isEqualTo("DONO");
		assertThat(dono.get("fuso_horario")).isEqualTo("America/Sao_Paulo");
		assertThat((String) dono.get("senha_hash")).startsWith("$2").doesNotContain(SENHA);
	}

	@Test
	void cadastroRecusaEmailJaUsadoMesmoComMaiusculasDiferentes() throws Exception {
		String email = emailNovo();
		cadastrar(email, null).andExpect(status().isCreated());

		cadastrar(email.toUpperCase(), null)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("E-mail já cadastrado"));
	}

	@Test
	void cadastroAceitaOutroFusoRegional() throws Exception {
		String email = emailNovo();
		cadastrar(email, "America/Manaus").andExpect(status().isCreated());

		String fuso = jdbc.queryForObject("""
				select e.fuso_horario from empresa e join usuario u on u.empresa_id = e.id
				where u.email = ?""", String.class, email);
		assertThat(fuso).isEqualTo("America/Manaus");
	}

	@ParameterizedTest
	@ValueSource(strings = { "-03:00", "UTC", "Etc/GMT+3", "Brazil/East", "America/Inexistente" })
	void cadastroRecusaFusoQueNaoEhZonaRegional(String fuso) throws Exception {
		cadastrar(emailNovo(), fuso).andExpect(status().isBadRequest());
	}

	@Test
	void cadastroValidaOsCampos() throws Exception {
		mvc.perform(post("/api/cadastro").with(tokenCsrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nomeEmpresa": " ", "nomeDono": "Ana", "email": "nao-e-email", "senha": "curta"}"""))
				.andExpect(status().isBadRequest());
	}

	@Test
	void cadastroSemTokenCsrfEhRecusado() throws Exception {
		mvc.perform(post("/api/cadastro").contentType(MediaType.APPLICATION_JSON)
				.content(cadastroJson(emailNovo(), null)))
				.andExpect(status().isForbidden());
	}

	// Login e sessão

	@Test
	void loginAbreSessaoQueIdentificaOUsuario() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);

		MockHttpSession sessao = login(email, SENHA);

		mvc.perform(get("/api/auth/eu").session(sessao))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(email))
				.andExpect(jsonPath("$.papel").value("DONO"))
				.andExpect(jsonPath("$.deveTrocarSenha").value(false));
	}

	@Test
	void senhaErradaEEmailInexistenteRecebemAMesmaResposta() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);

		String senhaErrada = tentarLogin(email, "outra-senha-123")
				.andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
		String emailInexistente = tentarLogin(emailNovo(), SENHA)
				.andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

		assertThat(senhaErrada).isEqualTo(emailInexistente);
	}

	@Test
	void usuarioInativoNaoConsegueEntrar() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		jdbc.update("update usuario set ativo = false where email = ?", email);

		tentarLogin(email, SENHA).andExpect(status().isUnauthorized());
	}

	@Test
	void semSessaoEndpointProtegidoResponde401() throws Exception {
		mvc.perform(get("/api/auth/eu")).andExpect(status().isUnauthorized());
	}

	@Test
	void loginTrocaOIdDaSessaoExistente() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession sessaoAnterior = new MockHttpSession();
		String idAnterior = sessaoAnterior.getId();

		// Simula o navegador enviando o cookie da sessão existente.
		mvc.perform(post("/api/auth/login").session(sessaoAnterior).with(tokenCsrf())
				.with(request -> {
					request.setRequestedSessionId(idAnterior);
					return request;
				})
				.contentType(MediaType.APPLICATION_JSON).content(loginJson(email, SENHA)))
				.andExpect(status().isOk());

		assertThat(sessaoAnterior.getId()).isNotEqualTo(idAnterior);
	}

	@Test
	void loginComTokenCsrfDoCookieFuncionaERenovaOToken() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		Cookie tokenInicial = mvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk()).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(tokenInicial).isNotNull();

		mvc.perform(post("/api/auth/login").cookie(tokenInicial)
				.contentType(MediaType.APPLICATION_JSON).content(loginJson(email, SENHA)))
				.andExpect(status().isForbidden());

		Cookie[] cookies = mvc.perform(post("/api/auth/login").cookie(tokenInicial)
				.header("X-XSRF-TOKEN", tokenInicial.getValue())
				.contentType(MediaType.APPLICATION_JSON).content(loginJson(email, SENHA)))
				.andExpect(status().isOk()).andReturn().getResponse().getCookies();

		// A resposta apaga o token antigo e grava o novo, nessa ordem. O navegador fica com o último.
		Cookie tokenNovo = Arrays.stream(cookies).filter(c -> c.getName().equals("XSRF-TOKEN"))
				.reduce((primeiro, ultimo) -> ultimo).orElseThrow();
		assertThat(tokenNovo.getValue()).isNotBlank().isNotEqualTo(tokenInicial.getValue());
	}

	@Test
	void usuarioDesativadoPerdeASessaoNaProximaRequisicao() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession sessao = login(email, SENHA);

		jdbc.update("update usuario set ativo = false where email = ?", email);

		mvc.perform(get("/api/auth/eu").session(sessao)).andExpect(status().isUnauthorized());
		assertThat(sessao.isInvalid()).isTrue();
	}

	@Test
	void versaoDeSessaoIncrementadaInvalidaASessao() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession sessao = login(email, SENHA);

		jdbc.update("update usuario set versao_sessao = versao_sessao + 1 where email = ?", email);

		mvc.perform(get("/api/auth/eu").session(sessao)).andExpect(status().isUnauthorized());
	}

	@Test
	void mudancaDePapelValeNaRequisicaoSeguinte() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession sessao = login(email, SENHA);

		jdbc.update("update usuario set papel = 'FUNCIONARIO' where email = ?", email);

		mvc.perform(get("/api/auth/eu").session(sessao))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.papel").value("FUNCIONARIO"));
	}

	@Test
	void logoutEncerraASessao() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession sessao = login(email, SENHA);

		mvc.perform(post("/api/auth/logout").session(sessao).with(tokenCsrf())).andExpect(status().isNoContent());

		mvc.perform(get("/api/auth/eu").session(sessao)).andExpect(status().isUnauthorized());
	}

	// Troca de senha

	@Test
	void trocaDeSenhaMantemASessaoAtualEDerrubaAsOutras() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession atual = login(email, SENHA);
		MockHttpSession outroDispositivo = login(email, SENHA);

		trocarSenha(atual, SENHA, "nova-senha-456").andExpect(status().isNoContent());

		mvc.perform(get("/api/auth/eu").session(atual)).andExpect(status().isOk());
		mvc.perform(get("/api/auth/eu").session(outroDispositivo)).andExpect(status().isUnauthorized());
		tentarLogin(email, SENHA).andExpect(status().isUnauthorized());
		tentarLogin(email, "nova-senha-456").andExpect(status().isOk());
	}

	@Test
	void trocaDeSenhaExigeASenhaAtualCorreta() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		MockHttpSession sessao = login(email, SENHA);

		trocarSenha(sessao, "senha-errada-1", "nova-senha-456").andExpect(status().isBadRequest());
		trocarSenha(sessao, SENHA, SENHA).andExpect(status().isBadRequest());
	}

	@Test
	void comTrocaDeSenhaPendenteSoATrocaEhPermitida() throws Exception {
		String email = emailNovo();
		cadastrar(email, null);
		jdbc.update("update usuario set deve_trocar_senha = true where email = ?", email);
		MockHttpSession sessao = login(email, SENHA);

		mvc.perform(get("/api/auth/eu").session(sessao))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.deveTrocarSenha").value(true));
		mvc.perform(get("/api/qualquer-recurso").session(sessao)).andExpect(status().isForbidden());

		trocarSenha(sessao, SENHA, "nova-senha-456").andExpect(status().isNoContent());

		// Liberado: agora a requisição chega ao Spring MVC, que não conhece a rota.
		mvc.perform(get("/api/qualquer-recurso").session(sessao)).andExpect(status().isNotFound());
	}

	// Apoio

	/**
	 * CSRF como a SPA faz: o mesmo valor no cookie XSRF-TOKEN e no cabeçalho
	 * X-XSRF-TOKEN. Não usa o csrf() do spring-security-test porque ele troca o
	 * repositório de tokens do filtro, e o cookie real deixaria de ser testado.
	 */
	private static RequestPostProcessor tokenCsrf() {
		return request -> {
			Cookie[] atuais = request.getCookies() == null ? new Cookie[0] : request.getCookies();
			Cookie[] cookies = Arrays.copyOf(atuais, atuais.length + 1);
			cookies[atuais.length] = new Cookie("XSRF-TOKEN", TOKEN_CSRF);
			request.setCookies(cookies);
			request.addHeader("X-XSRF-TOKEN", TOKEN_CSRF);
			return request;
		};
	}

	private static String emailNovo() {
		return "usuario-" + UUID.randomUUID() + "@teste.com";
	}

	private ResultActions cadastrar(String email, String fuso) throws Exception {
		return mvc.perform(post("/api/cadastro").with(tokenCsrf())
				.contentType(MediaType.APPLICATION_JSON).content(cadastroJson(email, fuso)));
	}

	private static String cadastroJson(String email, String fuso) {
		String campoFuso = fuso == null ? "" : ", \"fusoHorario\": \"" + fuso + "\"";
		return """
				{"nomeEmpresa": "Assistência Teste", "nomeDono": "Dona Teste", "email": "%s", "senha": "%s"%s}"""
				.formatted(email, SENHA, campoFuso);
	}

	private ResultActions tentarLogin(String email, String senha) throws Exception {
		return mvc.perform(post("/api/auth/login").with(tokenCsrf())
				.contentType(MediaType.APPLICATION_JSON).content(loginJson(email, senha)));
	}

	private MockHttpSession login(String email, String senha) throws Exception {
		MvcResult resultado = tentarLogin(email, senha).andExpect(status().isOk()).andReturn();
		return (MockHttpSession) resultado.getRequest().getSession(false);
	}

	private static String loginJson(String email, String senha) {
		return """
				{"email": "%s", "senha": "%s"}""".formatted(email, senha);
	}

	private ResultActions trocarSenha(MockHttpSession sessao, String senhaAtual, String novaSenha) throws Exception {
		return mvc.perform(post("/api/auth/senha").session(sessao).with(tokenCsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"senhaAtual": "%s", "novaSenha": "%s"}""".formatted(senhaAtual, novaSenha)));
	}

}
