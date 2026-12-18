package com.fixflow.seguranca;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fixflow.usuario.Usuario;
import com.fixflow.usuario.UsuarioRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Recarrega o usuário a cada requisição e encerra a sessão se ele foi desativado ou
 * se a versão da sessão mudou (ADR 0003).
 *
 * Não é bean: o Spring Boot o registraria também como filtro comum, e ele rodaria duas vezes.
 */
class SessaoUsuarioFilter extends OncePerRequestFilter {

	private static final Set<String> PERMITIDAS_COM_TROCA_PENDENTE = Set.of(
			"POST /api/auth/senha",
			"GET /api/auth/eu",
			"POST /api/auth/logout");

	private final UsuarioRepository usuarios;
	private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

	SessaoUsuarioFilter(UsuarioRepository usuarios) {
		this.usuarios = usuarios;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Authentication autenticacao = contextHolder.getContext().getAuthentication();
		if (autenticacao == null || !(autenticacao.getPrincipal() instanceof SessaoUsuario sessao)) {
			chain.doFilter(request, response);
			return;
		}

		Optional<Usuario> encontrado = usuarios.findById(sessao.usuarioId());
		if (encontrado.isEmpty() || !encontrado.get().isAtivo()
				|| encontrado.get().getVersaoSessao() != sessao.versaoSessao()) {
			// Segue como anônimo para o login funcionar mesmo com o cookie antigo.
			encerrarSessao(request);
			chain.doFilter(request, response);
			return;
		}

		Usuario usuario = encontrado.get();
		if (usuario.isDeveTrocarSenha() && !permitidaComTrocaPendente(request)) {
			response.setStatus(HttpStatus.FORBIDDEN.value());
			response.setContentType("application/problem+json");
			response.getWriter().write("""
					{"status":403,"title":"Forbidden","detail":"Troque a senha antes de continuar"}""");
			return;
		}

		SecurityContext contexto = contextHolder.createEmptyContext();
		contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
				UsuarioAutenticado.de(usuario), null,
				List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPapel().name()))));
		contextHolder.setContext(contexto);
		chain.doFilter(request, response);
	}

	private void encerrarSessao(HttpServletRequest request) {
		HttpSession sessao = request.getSession(false);
		if (sessao != null) {
			sessao.invalidate();
		}
		contextHolder.clearContext();
	}

	private static boolean permitidaComTrocaPendente(HttpServletRequest request) {
		return PERMITIDAS_COM_TROCA_PENDENTE.contains(request.getMethod() + " " + request.getRequestURI());
	}

}
