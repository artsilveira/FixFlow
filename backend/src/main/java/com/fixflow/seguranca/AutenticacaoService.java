package com.fixflow.seguranca;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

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

	AutenticacaoService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
		this.usuarios = usuarios;
		this.passwordEncoder = passwordEncoder;
		this.hashParaEmailInexistente = passwordEncoder.encode("senha-que-nunca-confere");
	}

	/** E-mail inexistente, senha errada e usuário inativo recebem a mesma resposta. */
	@Transactional(readOnly = true)
	Usuario autenticar(String email, String senha) {
		Optional<Usuario> usuario = usuarios.buscarPorEmail(Usuario.normalizarEmail(email));
		String hash = usuario.map(Usuario::getSenhaHash).orElse(hashParaEmailInexistente);
		boolean senhaConfere = passwordEncoder.matches(senha, hash);

		if (usuario.isEmpty() || !senhaConfere || !usuario.get().isAtivo()) {
			throw new ResponseStatusException(UNAUTHORIZED, "E-mail ou senha inválidos");
		}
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
