package com.fixflow.seguranca;

import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.function.Predicate;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limita por IP um grupo de endpoints. Cada instância tem sua própria contagem.
 * Atrás de um proxy reverso, o IP real depende de server.forward-headers-strategy.
 */
class LimitePorIpFilter extends OncePerRequestFilter {

	static final int REQUISICOES_POR_MINUTO = 20;

	static final int CONSULTAS_PUBLICAS_POR_MINUTO = 60;

	private static final Set<String> CALCULAM_BCRYPT = Set.of("/api/auth/login", "/api/auth/senha", "/api/cadastro");

	private final LimiteDeTentativas limite;
	private final Predicate<HttpServletRequest> limitada;

	private LimitePorIpFilter(int porMinuto, Predicate<HttpServletRequest> limitada) {
		this.limite = new LimiteDeTentativas(porMinuto, Duration.ofMinutes(1));
		this.limitada = limitada;
	}

	/** Os endpoints que calculam bcrypt, limitados antes desse cálculo. */
	static LimitePorIpFilter contraForcaBruta() {
		return new LimitePorIpFilter(REQUISICOES_POR_MINUTO,
				request -> "POST".equals(request.getMethod()) && CALCULAM_BCRYPT.contains(caminho(request)));
	}

	/** Os endpoints abertos pelo link do cliente, sem login. */
	static LimitePorIpFilter paginasPublicas() {
		return new LimitePorIpFilter(CONSULTAS_PUBLICAS_POR_MINUTO,
				request -> caminho(request).startsWith("/api/publico/"));
	}

	/** Caminho já decodificado, como o roteamento o vê: /api/%70ublico também é /api/publico. */
	private static String caminho(HttpServletRequest request) {
		return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !limitada.test(request);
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
