package com.fixflow.seguranca;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fixflow.usuario.Papel;
import com.fixflow.usuario.Usuario;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O logout é tratado pelo próprio Spring Security em POST /api/auth/logout. */
@RestController
@RequestMapping("/api/auth")
class AutenticacaoController {

	private final AutenticacaoService autenticacaoService;
	private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
	private final SecurityContextRepository securityContextRepository;
	private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

	AutenticacaoController(AutenticacaoService autenticacaoService,
			SessionAuthenticationStrategy sessionAuthenticationStrategy,
			SecurityContextRepository securityContextRepository) {
		this.autenticacaoService = autenticacaoService;
		this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
		this.securityContextRepository = securityContextRepository;
	}

	/** A SPA chama este endpoint ao abrir, para receber o cookie XSRF-TOKEN antes do primeiro POST. */
	@GetMapping("/csrf")
	CsrfResponse csrf(CsrfToken token) {
		return new CsrfResponse(token.getHeaderName(), token.getToken());
	}

	@PostMapping("/login")
	UsuarioResponse login(@Valid @RequestBody LoginRequest login, HttpServletRequest request,
			HttpServletResponse response) {
		Usuario usuario = autenticacaoService.autenticar(login.email(), login.senha());
		iniciarSessao(usuario, request, response);
		return UsuarioResponse.de(usuario);
	}

	@GetMapping("/eu")
	UsuarioResponse eu(@AuthenticationPrincipal UsuarioAutenticado usuario) {
		return new UsuarioResponse(usuario.id(), usuario.nome(), usuario.email(), usuario.papel(),
				usuario.deveTrocarSenha());
	}

	/** Mantém esta sessão (com novo id) e invalida todas as outras do usuário. */
	@PostMapping("/senha")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void trocarSenha(@AuthenticationPrincipal UsuarioAutenticado usuario,
			@Valid @RequestBody TrocaSenhaRequest troca, HttpServletRequest request, HttpServletResponse response) {
		Usuario atualizado = autenticacaoService.trocarSenha(usuario.id(), troca.senhaAtual(), troca.novaSenha());
		iniciarSessao(atualizado, request, response);
	}

	/** Grava na sessão o id do usuário e a versão de sessão atual dele. */
	private void iniciarSessao(Usuario usuario, HttpServletRequest request, HttpServletResponse response) {
		Authentication autenticacao = UsernamePasswordAuthenticationToken.authenticated(
				new SessaoUsuario(usuario.getId(), usuario.getVersaoSessao()), null, List.of());
		sessionAuthenticationStrategy.onAuthentication(autenticacao, request, response);

		SecurityContext contexto = contextHolder.createEmptyContext();
		contexto.setAuthentication(autenticacao);
		contextHolder.setContext(contexto);
		securityContextRepository.saveContext(contexto, request, response);

		// O novo token CSRF só é gravado no cookie quando é lido. Lendo aqui,
		// ele já vai na resposta e a SPA pode fazer o próximo POST.
		CsrfToken novoToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
		if (novoToken != null) {
			novoToken.getToken();
		}
	}

	record LoginRequest(@NotBlank String email, @NotBlank String senha) {
	}

	/** Máximo de 64 caracteres porque o bcrypt considera só os primeiros 72 bytes. */
	record TrocaSenhaRequest(@NotBlank String senhaAtual, @NotBlank @Size(min = 8, max = 64) String novaSenha) {
	}

	record UsuarioResponse(Long id, String nome, String email, Papel papel, boolean deveTrocarSenha) {

		static UsuarioResponse de(Usuario usuario) {
			return new UsuarioResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPapel(),
					usuario.isDeveTrocarSenha());
		}

	}

	record CsrfResponse(String headerName, String token) {
	}

}
