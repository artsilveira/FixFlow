package com.fixflow.seguranca;

import java.io.IOException;
import java.time.Duration;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limita por IP os endpoints que qualquer pessoa pode chamar e que calculam
 * bcrypt: login, cadastro e troca de senha. Responde 429 antes de qualquer
 * trabalho caro.
 *
 * Usa o IP de quem conectou. Atrás de um proxy reverso, é preciso configurar
 * os cabeçalhos encaminhados, senão todos os clientes contam como um só IP.
 */
class LimitePorIpFilter extends OncePerRequestFilter {

	static final int REQUISICOES_POR_MINUTO = 20;

	private static final Set<String> LIMITADAS = Set.of("/api/auth/login", "/api/auth/senha", "/api/cadastro");

	private final LimiteDeTentativas limite = new LimiteDeTentativas(REQUISICOES_POR_MINUTO, Duration.ofMinutes(1));

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !"POST".equals(request.getMethod()) || !LIMITADAS.contains(request.getRequestURI());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String ip = request.getRemoteAddr();
		if (limite.atingido(ip)) {
			response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.setCharacterEncoding("UTF-8");
			response.getWriter().write("""
					{"status":429,"title":"Too Many Requests","detail":"Muitas tentativas. Aguarde um minuto."}""");
			return;
		}
		limite.registrar(ip);
		chain.doFilter(request, response);
	}

}
