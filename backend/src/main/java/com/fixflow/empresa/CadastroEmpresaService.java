package com.fixflow.empresa;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.usuario.Usuario;
import com.fixflow.usuario.UsuarioRepository;

@Service
class CadastroEmpresaService {

	private final EmpresaRepository empresas;
	private final UsuarioRepository usuarios;
	private final PasswordEncoder passwordEncoder;

	CadastroEmpresaService(EmpresaRepository empresas, UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
		this.empresas = empresas;
		this.usuarios = usuarios;
		this.passwordEncoder = passwordEncoder;
	}

	/** Cria a empresa e o dono numa única transação: ou os dois existem, ou nenhum. */
	@Transactional
	Usuario cadastrar(CadastroEmpresaRequest request) {
		String fuso = request.fusoHorario() == null ? FusoHorario.PADRAO : request.fusoHorario();
		if (!FusoHorario.ehValido(fuso)) {
			throw new ResponseStatusException(BAD_REQUEST,
					"Fuso horário inválido: use uma zona regional IANA, como America/Sao_Paulo");
		}
		// A verificação prévia dá uma mensagem clara; o índice único no banco
		// continua garantindo a regra se dois cadastros chegarem ao mesmo tempo.
		if (usuarios.buscarPorEmail(request.email()).isPresent()) {
			throw new ResponseStatusException(CONFLICT, "E-mail já cadastrado");
		}

		Empresa empresa = empresas.save(new Empresa(request.nomeEmpresa().strip(), fuso));
		return usuarios.save(Usuario.novoDono(empresa.getId(), request.nomeDono().strip(),
				request.email(), passwordEncoder.encode(request.senha())));
	}

}
