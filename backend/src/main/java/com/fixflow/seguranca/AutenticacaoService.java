package com.fixflow.seguranca;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Duration;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.usuario.Usuario;
import com.fixflow.usuario.UsuarioRepository;

@Service
class AutenticacaoService {

	private final UsuarioRepository usuarios;
	private final PasswordEncoder passwordEncoder;

	/**
	 * Hash comparado quando o e-mail não existe, para que a resposta demore o
	 * mesmo que uma senha errada e não revele quais e-mails estão cadastrados.
	 */
	private final String hashParaEmailInexistente;

	/**
	 * Falhas de login por e-mail. Atingido o limite, o e-mail fica bloqueado até a
	 * janela vencer, mesmo com a senha certa: assim não dá para testar senhas sem fim.
	 * O custo aceito é que alguém pode bloquear o login de outra pessoa por 15 minutos.
	 */
	static final int FALHAS_DE_LOGIN_PERMITIDAS = 5;

	private final LimiteDeTentativas falhasDeLogin = new LimiteDeTentativas(FALHAS_DE_LOGIN_PERMITIDAS,
			Duration.ofMinutes(15));

	AutenticacaoService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
		this.usuarios = usuarios;
		this.passwordEncoder = passwordEncoder;
		this.hashParaEmailInexistente = passwordEncoder.encode("senha-que-nunca-confere");
	}

	/** E-mail inexistente, senha errada e usuário inativo recebem a mesma resposta. */
	@Transactional(readOnly = true)
	Usuario autenticar(String email, String senha) {
		String emailNormalizado = Usuario.normalizarEmail(email);
		if (falhasDeLogin.atingido(emailNormalizado)) {
			throw new ResponseStatusException(TOO_MANY_REQUESTS, "Muitas tentativas. Tente de novo em alguns minutos.");
		}

		Optional<Usuario> usuario = usuarios.buscarPorEmail(emailNormalizado);
		String hash = usuario.map(Usuario::getSenhaHash).orElse(hashParaEmailInexistente);
		boolean senhaConfere = passwordEncoder.matches(senha, hash);

		if (usuario.isEmpty() || !senhaConfere || !usuario.get().isAtivo()) {
			falhasDeLogin.registrar(emailNormalizado);
			throw new ResponseStatusException(UNAUTHORIZED, "E-mail ou senha inválidos");
		}
		falhasDeLogin.esquecer(emailNormalizado);
		return usuario.get();
	}

	/** Troca a senha e invalida as outras sessões. Devolve o usuário já com a nova versão da sessão. */
	@Transactional
	Usuario trocarSenha(long usuarioId, String senhaAtual, String novaSenha) {
		Usuario usuario = usuarios.findById(usuarioId).orElseThrow();
		if (!passwordEncoder.matches(senhaAtual, usuario.getSenhaHash())) {
			throw new ResponseStatusException(BAD_REQUEST, "Senha atual incorreta");
		}
		if (passwordEncoder.matches(novaSenha, usuario.getSenhaHash())) {
			throw new ResponseStatusException(BAD_REQUEST, "A nova senha precisa ser diferente da atual");
		}

		usuarios.trocarSenha(usuarioId, passwordEncoder.encode(novaSenha));
		return usuarios.findById(usuarioId).orElseThrow();
	}

}
