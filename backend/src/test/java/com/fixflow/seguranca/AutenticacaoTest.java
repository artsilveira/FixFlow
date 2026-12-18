package com.fixflow.seguranca;

import static com.fixflow.ApiDeTeste.SENHA;
import static com.fixflow.ApiDeTeste.cadastroJson;
import static com.fixflow.ApiDeTeste.comoNavegador;
import static com.fixflow.ApiDeTeste.emailNovo;
import static com.fixflow.ApiDeTeste.ipNovo;
import static com.fixflow.ApiDeTeste.loginJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.Map;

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

import com.fixflow.ApiDeTeste;
import com.fixflow.TesteIntegracao;

import jakarta.servlet.http.Cookie;

@TesteIntegracao
class AutenticacaoTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	ApiDeTeste api;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void cadastroCriaEmpresaEDonoComEmailNormalizadoESenhaComHash() throws Exception {
		String email = emailNovo();

		api.cadastrar(email.toUpperCase(), null).andExpect(status().isCreated());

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
		api.cadastrar(email, null).andExpect(status().isCreated());

		api.cadastrar(email.toUpperCase(), null)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("E-mail já cadastrado"));
	}

	@Test
	void cadastroAceitaOutroFusoRegional() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, "America/Manaus").andExpect(status().isCreated());

		String fuso = jdbc.queryForObject("""
				select e.fuso_horario from empresa e join usuario u on u.empresa_id = e.id
				where u.email = ?""", String.class, email);
		assertThat(fuso).isEqualTo("America/Manaus");
	}

	@ParameterizedTest
	@ValueSource(strings = { "-03:00", "UTC", "Etc/GMT+3", "Brazil/East", "America/Inexistente" })
	void cadastroRecusaFusoQueNaoEhZonaRegional(String fuso) throws Exception {
		api.cadastrar(emailNovo(), fuso).andExpect(status().isBadRequest());
	}

	@Test
	void cadastroValidaOsCampos() throws Exception {
		mvc.perform(post("/api/cadastro").with(comoNavegador()).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nomeEmpresa": " ", "nomeDono": "Ana", "email": "nao-e-email", "senha": "curta"}"""))
				.andExpect(status().isBadRequest());
	}

	@Test
	void cadastroRecusaNomeFeitoSoDeEspacoUnicode() throws Exception {
		mvc.perform(post("/api/cadastro").with(comoNavegador()).contentType(MediaType.APPLICATION_JSON)
				.content(cadastroJson(emailNovo(), null).replace("Dona Teste", "\u2003")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void cadastroSemTokenCsrfEhRecusado() throws Exception {
		mvc.perform(post("/api/cadastro").contentType(MediaType.APPLICATION_JSON)
				.content(cadastroJson(emailNovo(), null)))
				.andExpect(status().isForbidden());
	}

	@Test
	void loginAbreSessaoQueIdentificaOUsuario() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);

		MockHttpSession sessao = api.login(email, SENHA);

		mvc.perform(get("/api/auth/eu").session(sessao))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(email))
				.andExpect(jsonPath("$.papel").value("DONO"))
				.andExpect(jsonPath("$.deveTrocarSenha").value(false));
	}

	@Test
	void senhaErradaEEmailInexistenteRecebemAMesmaResposta() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);

		String senhaErrada = api.tentarLogin(email, "outra-senha-123")
				.andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
		String emailInexistente = api.tentarLogin(emailNovo(), SENHA)
				.andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

		assertThat(senhaErrada).isEqualTo(emailInexistente);
	}

	@Test
	void usuarioInativoNaoConsegueEntrar() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		jdbc.update("update usuario set ativo = false where email = ?", email);

		api.tentarLogin(email, SENHA).andExpect(status().isUnauthorized());
	}

	@Test
	void semSessaoEndpointProtegidoResponde401() throws Exception {
		mvc.perform(get("/api/auth/eu")).andExpect(status().isUnauthorized());
	}

	@Test
	void requisicaoAnonimaNaoCriaSessao() throws Exception {
		MvcResult resultado = mvc.perform(get("/api/qualquer-recurso"))
				.andExpect(status().isUnauthorized()).andReturn();

		assertThat(resultado.getRequest().getSession(false)).isNull();
	}

	@Test
	void loginBloqueiaOEmailDepoisDeFalhasSeguidas() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		for (int i = 0; i < AutenticacaoService.FALHAS_DE_LOGIN_PERMITIDAS; i++) {
			api.tentarLogin(email, "senha-errada-1").andExpect(status().isUnauthorized());
		}

		// Bloqueado mesmo com a senha certa, enquanto a janela não vence.
		api.tentarLogin(email, SENHA).andExpect(status().isTooManyRequests());

		String outroEmail = emailNovo();
		api.cadastrar(outroEmail, null);
		api.tentarLogin(outroEmail, SENHA).andExpect(status().isOk());
	}

	@Test
	void loginCertoZeraAsFalhas() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		for (int i = 0; i < AutenticacaoService.FALHAS_DE_LOGIN_PERMITIDAS - 1; i++) {
			api.tentarLogin(email, "senha-errada-1").andExpect(status().isUnauthorized());
		}
		api.tentarLogin(email, SENHA).andExpect(status().isOk());

		api.tentarLogin(email, "senha-errada-1").andExpect(status().isUnauthorized());
		api.tentarLogin(email, SENHA).andExpect(status().isOk());
	}

	@Test
	void limitePorIpResponde429SoParaOIpQueExcedeu() throws Exception {
		String ip = ipNovo();
		for (int i = 0; i < LimitePorIpFilter.REQUISICOES_POR_MINUTO; i++) {
			cadastroInvalidoDoIp(ip).andExpect(status().isBadRequest());
		}

		cadastroInvalidoDoIp(ip).andExpect(status().isTooManyRequests());
		cadastroInvalidoDoIp(ipNovo()).andExpect(status().isBadRequest());
	}

	@Test
	void loginTrocaOIdDaSessaoExistente() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		MockHttpSession sessaoAnterior = new MockHttpSession();
		String idAnterior = sessaoAnterior.getId();

		// Simula o navegador enviando o cookie da sessão existente.
		mvc.perform(post("/api/auth/login").session(sessaoAnterior).with(comoNavegador())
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
		api.cadastrar(email, null);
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
		api.cadastrar(email, null);
		MockHttpSession sessao = api.login(email, SENHA);

		jdbc.update("update usuario set ativo = false where email = ?", email);

		mvc.perform(get("/api/auth/eu").session(sessao)).andExpect(status().isUnauthorized());
		assertThat(sessao.isInvalid()).isTrue();
	}

	@Test
	void versaoDeSessaoIncrementadaInvalidaASessao() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		MockHttpSession sessao = api.login(email, SENHA);

		jdbc.update("update usuario set versao_sessao = versao_sessao + 1 where email = ?", email);

		mvc.perform(get("/api/auth/eu").session(sessao)).andExpect(status().isUnauthorized());
	}

	@Test
	void mudancaDePapelValeNaRequisicaoSeguinte() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		MockHttpSession sessao = api.login(email, SENHA);

		jdbc.update("update usuario set papel = 'FUNCIONARIO' where email = ?", email);

		mvc.perform(get("/api/auth/eu").session(sessao))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.papel").value("FUNCIONARIO"));
	}

	@Test
	void logoutEncerraASessao() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		MockHttpSession sessao = api.login(email, SENHA);

		mvc.perform(post("/api/auth/logout").session(sessao).with(comoNavegador())).andExpect(status().isNoContent());

		mvc.perform(get("/api/auth/eu").session(sessao)).andExpect(status().isUnauthorized());
	}

	@Test
	void trocaDeSenhaMantemASessaoAtualEDerrubaAsOutras() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		MockHttpSession atual = api.login(email, SENHA);
		MockHttpSession outroDispositivo = api.login(email, SENHA);

		api.trocarSenha(atual, SENHA, "nova-senha-456").andExpect(status().isNoContent());

		mvc.perform(get("/api/auth/eu").session(atual)).andExpect(status().isOk());
		mvc.perform(get("/api/auth/eu").session(outroDispositivo)).andExpect(status().isUnauthorized());
		api.tentarLogin(email, SENHA).andExpect(status().isUnauthorized());
		api.tentarLogin(email, "nova-senha-456").andExpect(status().isOk());
	}

	@Test
	void trocaDeSenhaExigeASenhaAtualCorreta() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		MockHttpSession sessao = api.login(email, SENHA);

		api.trocarSenha(sessao, "senha-errada-1", "nova-senha-456").andExpect(status().isBadRequest());
		api.trocarSenha(sessao, SENHA, SENHA).andExpect(status().isBadRequest());
	}

	@Test
	void comTrocaDeSenhaPendenteSoATrocaEhPermitida() throws Exception {
		String email = emailNovo();
		api.cadastrar(email, null);
		jdbc.update("update usuario set deve_trocar_senha = true where email = ?", email);
		MockHttpSession sessao = api.login(email, SENHA);

		mvc.perform(get("/api/auth/eu").session(sessao))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.deveTrocarSenha").value(true));
		mvc.perform(get("/api/qualquer-recurso").session(sessao)).andExpect(status().isForbidden());

		api.trocarSenha(sessao, SENHA, "nova-senha-456").andExpect(status().isNoContent());

		// Liberado: agora a requisição chega ao Spring MVC, que não conhece a rota.
		mvc.perform(get("/api/qualquer-recurso").session(sessao)).andExpect(status().isNotFound());
	}

	private ResultActions cadastroInvalidoDoIp(String ip) throws Exception {
		return mvc.perform(post("/api/cadastro").with(comoNavegador())
				.with(request -> {
					request.setRemoteAddr(ip);
					return request;
				})
				.contentType(MediaType.APPLICATION_JSON).content("{}"));
	}

}
