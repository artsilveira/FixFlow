package com.fixflow.usuario;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.security.SecureRandom;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Todas as operações recebem o empresaId do dono logado: usuário de outra empresa responde 404. */
@Service
class GestaoUsuariosService {

	/** Sem caracteres fáceis de confundir ao ditar ou copiar (0/O, 1/l/I). */
	private static final String CARACTERES_DA_SENHA = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
	private static final int TAMANHO_DA_SENHA = 12;

	private final UsuarioRepository usuarios;
	private final PasswordEncoder passwordEncoder;
	private final SecureRandom aleatorio = new SecureRandom();

	GestaoUsuariosService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
		this.usuarios = usuarios;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	List<Usuario> listar(long empresaId) {
		return usuarios.findByEmpresaIdOrderByNomeAsc(empresaId);
	}

	@Transactional
	UsuarioCriado criar(long empresaId, String nome, String email, Papel papel) {
		if (usuarios.buscarPorEmail(email).isPresent()) {
			throw new ResponseStatusException(CONFLICT, "E-mail já cadastrado");
		}
		String senha = gerarSenhaProvisoria();
		Usuario usuario = usuarios.save(
				Usuario.comSenhaProvisoria(empresaId, nome, email, papel, passwordEncoder.encode(senha)));
		return new UsuarioCriado(usuario, senha);
	}

	@Transactional
	Usuario mudarPapel(long empresaId, long usuarioId, Papel papel) {
		usuarios.travarEmpresa(empresaId);
		Usuario usuario = buscar(empresaId, usuarioId);
		if (usuario.getPapel() == papel) {
			return usuario;
		}
		exigirOutroDonoAtivo(usuario);
		usuarios.mudarPapel(usuarioId, papel);
		return buscar(empresaId, usuarioId);
	}

	/** Também derruba as sessões abertas: reativar depois não as ressuscita. */
	@Transactional
	Usuario desativar(long empresaId, long usuarioId) {
		usuarios.travarEmpresa(empresaId);
		Usuario usuario = buscar(empresaId, usuarioId);
		if (!usuario.isAtivo()) {
			return usuario;
		}
		exigirOutroDonoAtivo(usuario);
		usuarios.desativar(usuarioId);
		return buscar(empresaId, usuarioId);
	}

	@Transactional
	Usuario reativar(long empresaId, long usuarioId) {
		Usuario usuario = buscar(empresaId, usuarioId);
		if (usuario.isAtivo()) {
			return usuario;
		}
		usuarios.reativar(usuarioId);
		return buscar(empresaId, usuarioId);
	}

	/** O dono troca a própria senha pelo fluxo normal, que exige a senha atual. */
	@Transactional
	String redefinirSenha(long empresaId, long usuarioId, long donoId) {
		if (usuarioId == donoId) {
			throw new ResponseStatusException(BAD_REQUEST, "Para a própria senha, use a troca de senha");
		}
		buscar(empresaId, usuarioId);
		String senha = gerarSenhaProvisoria();
		usuarios.redefinirSenha(usuarioId, passwordEncoder.encode(senha));
		return senha;
	}

	private Usuario buscar(long empresaId, long usuarioId) {
		return usuarios.findByIdAndEmpresaId(usuarioId, empresaId)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Usuário não encontrado"));
	}

	/** Chamado com a empresa travada, para duas alterações simultâneas não removerem os dois últimos donos. */
	private void exigirOutroDonoAtivo(Usuario usuario) {
		if (usuario.getPapel() == Papel.DONO && usuario.isAtivo()
				&& usuarios.contarDonosAtivos(usuario.getEmpresaId()) <= 1) {
			throw new ResponseStatusException(CONFLICT, "A empresa precisa de pelo menos um dono ativo");
		}
	}

	private String gerarSenhaProvisoria() {
		StringBuilder senha = new StringBuilder(TAMANHO_DA_SENHA);
		for (int i = 0; i < TAMANHO_DA_SENHA; i++) {
			senha.append(CARACTERES_DA_SENHA.charAt(aleatorio.nextInt(CARACTERES_DA_SENHA.length())));
		}
		return senha.toString();
	}

	record UsuarioCriado(Usuario usuario, String senhaProvisoria) {
	}

}
