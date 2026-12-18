package com.fixflow;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * Operações da API usadas por vários testes. Cada requisição vem de um IP próprio e
 * cada conta de um e-mail novo, então os testes não interferem uns nos outros.
 */
public class ApiDeTeste {

	public static final String SENHA = "senha-forte-123";

	private static final String TOKEN_CSRF = "token-csrf-de-teste";

	private static final AtomicInteger proximoIp = new AtomicInteger();

	private final MockMvc mvc;

	public ApiDeTeste(MockMvc mvc) {
		this.mvc = mvc;
	}

	/**
	 * CSRF por cookie e cabeçalho, como a SPA faz. O csrf() do spring-security-test
	 * substituiria o repositório de tokens e deixaria o cookie real sem teste.
	 */
	public static RequestPostProcessor comoNavegador() {
		return request -> {
			request.setRemoteAddr(ipNovo());
			Cookie[] atuais = request.getCookies() == null ? new Cookie[0] : request.getCookies();
			Cookie[] cookies = Arrays.copyOf(atuais, atuais.length + 1);
			cookies[atuais.length] = new Cookie("XSRF-TOKEN", TOKEN_CSRF);
			request.setCookies(cookies);
			request.addHeader("X-XSRF-TOKEN", TOKEN_CSRF);
			return request;
		};
	}

	public static String ipNovo() {
		int n = proximoIp.incrementAndGet();
		return "10.0." + (n / 250) + "." + (n % 250 + 1);
	}

	public static String emailNovo() {
		return "usuario-" + UUID.randomUUID() + "@teste.com";
	}

	public static String cadastroJson(String email, String fuso) {
		String campoFuso = fuso == null ? "" : ", \"fusoHorario\": \"" + fuso + "\"";
		return """
				{"nomeEmpresa": "Assistência Teste", "nomeDono": "Dona Teste", "email": "%s", "senha": "%s"%s}"""
				.formatted(email, SENHA, campoFuso);
	}

	public static String loginJson(String email, String senha) {
		return """
				{"email": "%s", "senha": "%s"}""".formatted(email, senha);
	}

	public ResultActions cadastrar(String email, String fuso) throws Exception {
		return mvc.perform(post("/api/cadastro").with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content(cadastroJson(email, fuso)));
	}

	/** Cria uma empresa e devolve a sessão do dono. */
	public MockHttpSession novaEmpresa() throws Exception {
		String email = emailNovo();
		cadastrar(email, null).andExpect(status().isCreated());
		return login(email, SENHA);
	}

	/** Cria um funcionário na empresa do dono e devolve a sessão dele, já com senha própria. */
	public MockHttpSession novoFuncionario(MockHttpSession dono) throws Exception {
		String email = emailNovo();
		String resposta = mvc.perform(post("/api/usuarios").session(dono).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nome": "Funcionário Teste", "email": "%s", "papel": "FUNCIONARIO"}""".formatted(email)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String senhaProvisoria = JsonPath.read(resposta, "$.senhaProvisoria");
		MockHttpSession funcionario = login(email, senhaProvisoria);
		trocarSenha(funcionario, senhaProvisoria, SENHA).andExpect(status().isNoContent());
		return funcionario;
	}

	public ResultActions tentarLogin(String email, String senha) throws Exception {
		return mvc.perform(post("/api/auth/login").with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON).content(loginJson(email, senha)));
	}

	public MockHttpSession login(String email, String senha) throws Exception {
		return (MockHttpSession) tentarLogin(email, senha).andExpect(status().isOk())
				.andReturn().getRequest().getSession(false);
	}

	public ResultActions trocarSenha(MockHttpSession sessao, String senhaAtual, String novaSenha) throws Exception {
		return mvc.perform(post("/api/auth/senha").session(sessao).with(comoNavegador())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"senhaAtual": "%s", "novaSenha": "%s"}""".formatted(senhaAtual, novaSenha)));
	}

}
