package com.fixflow.usuario;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Só para DONO (SecurityConfig). As senhas provisórias aparecem uma única vez, nesta resposta. */
@RestController
@RequestMapping("/api/usuarios")
class UsuarioController {

	private final GestaoUsuariosService gestaoUsuarios;

	UsuarioController(GestaoUsuariosService gestaoUsuarios) {
		this.gestaoUsuarios = gestaoUsuarios;
	}

	@GetMapping
	List<UsuarioResponse> listar(@AuthenticationPrincipal UsuarioAutenticado dono) {
		return gestaoUsuarios.listar(dono.empresaId()).stream().map(UsuarioResponse::de).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	UsuarioCriadoResponse criar(@AuthenticationPrincipal UsuarioAutenticado dono,
			@Valid @RequestBody CriarUsuarioRequest request) {
		GestaoUsuariosService.UsuarioCriado criado = gestaoUsuarios.criar(dono.empresaId(), request.nome(),
				request.email(), request.papel());
		return new UsuarioCriadoResponse(UsuarioResponse.de(criado.usuario()), criado.senhaProvisoria());
	}

	@PutMapping("/{id}/papel")
	UsuarioResponse mudarPapel(@AuthenticationPrincipal UsuarioAutenticado dono, @PathVariable long id,
			@Valid @RequestBody MudarPapelRequest request) {
		return UsuarioResponse.de(gestaoUsuarios.mudarPapel(dono.empresaId(), id, request.papel()));
	}

	@PostMapping("/{id}/desativar")
	UsuarioResponse desativar(@AuthenticationPrincipal UsuarioAutenticado dono, @PathVariable long id) {
		return UsuarioResponse.de(gestaoUsuarios.desativar(dono.empresaId(), id));
	}

	@PostMapping("/{id}/reativar")
	UsuarioResponse reativar(@AuthenticationPrincipal UsuarioAutenticado dono, @PathVariable long id) {
		return UsuarioResponse.de(gestaoUsuarios.reativar(dono.empresaId(), id));
	}

	@PostMapping("/{id}/senha-provisoria")
	SenhaProvisoriaResponse redefinirSenha(@AuthenticationPrincipal UsuarioAutenticado dono, @PathVariable long id) {
		return new SenhaProvisoriaResponse(gestaoUsuarios.redefinirSenha(dono.empresaId(), id, dono.id()));
	}

	record CriarUsuarioRequest(
			@NotBlank @Size(max = 120) String nome,
			@NotBlank @Email @Size(max = 254) String email,
			@NotNull Papel papel) {

		/** Antes da validação, pelo mesmo motivo de CadastroEmpresaRequest. */
		CriarUsuarioRequest {
			nome = nome == null ? null : nome.strip();
			email = email == null ? null : email.strip();
		}

	}

	record MudarPapelRequest(@NotNull Papel papel) {
	}

	record UsuarioResponse(Long id, String nome, String email, Papel papel, boolean ativo, boolean deveTrocarSenha) {

		static UsuarioResponse de(Usuario usuario) {
			return new UsuarioResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPapel(),
					usuario.isAtivo(), usuario.isDeveTrocarSenha());
		}

	}

	record UsuarioCriadoResponse(UsuarioResponse usuario, String senhaProvisoria) {
	}

	record SenhaProvisoriaResponse(String senhaProvisoria) {
	}

}
