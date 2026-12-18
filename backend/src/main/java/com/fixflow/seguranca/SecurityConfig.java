package com.fixflow.seguranca;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.savedrequest.NullRequestCache;

import com.fixflow.usuario.UsuarioRepository;

import jakarta.servlet.DispatcherType;

/**
 * Sessão com cookie (ADR 0003). O token CSRF vai no cookie XSRF-TOKEN e volta no
 * cabeçalho X-XSRF-TOKEN: outro site não consegue ler o cookie para montar o cabeçalho.
 */
@Configuration
class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, UsuarioRepository usuarios,
			SecurityContextRepository securityContextRepository, CsrfTokenRepository csrfTokenRepository)
			throws Exception {
		http
				.securityContext(contexto -> contexto.securityContextRepository(securityContextRepository))
				// Só serve ao login por formulário e criaria uma sessão a cada GET anônimo.
				.requestCache(cache -> cache.requestCache(new NullRequestCache()))
				.csrf(csrf -> csrf
						.csrfTokenRepository(csrfTokenRepository)
						.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
				.authorizeHttpRequests(rotas -> rotas
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.POST, "/api/cadastro", "/api/auth/login").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/auth/csrf", "/api/publico/**").permitAll()
						.requestMatchers("/api/usuarios/**").hasRole("DONO")
						.anyRequest().authenticated())
				.exceptionHandling(erros -> erros.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
				.logout(logout -> logout
						.logoutUrl("/api/auth/logout")
						.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
				.addFilterAfter(new SessaoUsuarioFilter(usuarios), SecurityContextHolderFilter.class)
				.addFilterBefore(LimitePorIpFilter.contraForcaBruta(), CsrfFilter.class)
				.addFilterBefore(LimitePorIpFilter.paginasPublicas(), CsrfFilter.class)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable);
		return http.build();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	CsrfTokenRepository csrfTokenRepository() {
		CookieCsrfTokenRepository repositorio = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repositorio.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Lax"));
		return repositorio;
	}

	/** Novo id de sessão (contra fixação de sessão) e novo token CSRF no login e na troca de senha. */
	@Bean
	SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrfTokenRepository) {
		CsrfAuthenticationStrategy novoTokenCsrf = new CsrfAuthenticationStrategy(csrfTokenRepository);
		novoTokenCsrf.setRequestHandler(new CsrfTokenRequestAttributeHandler());
		return new CompositeSessionAuthenticationStrategy(
				List.of(new ChangeSessionIdAuthenticationStrategy(), novoTokenCsrf));
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}
