package com.fixflow.ordemservico;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.ordemservico.OrdemServico.EntradaDoAparelho;
import com.fixflow.seguranca.UsuarioAutenticado;
import com.fixflow.usuario.Papel;

/**
 * Toda alteração segue o roteiro do ADR 0004: trava a OS, confere a versão que a tela mostrou,
 * altera e registra o histórico na mesma transação.
 */
@Service
class OrdemServicoService {

	static final int LIMITE_DA_FILA = 200;

	private final OrdemServicoRepository ordens;
	private final HistoricoOSRepository historico;
	private final JdbcClient jdbc;

	OrdemServicoService(OrdemServicoRepository ordens, HistoricoOSRepository historico, JdbcClient jdbc) {
		this.ordens = ordens;
		this.historico = historico;
		this.jdbc = jdbc;
	}

	/** Contador da empresa, depois a OS, depois o histórico (modelagem, regra transacional 5). */
	@Transactional
	OrdemServico abrir(UsuarioAutenticado usuario, long equipamentoId, EntradaDoAparelho entrada,
			String observacao) {
		ordens.buscarAparelho(equipamentoId, usuario.empresaId())
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Equipamento não encontrado"));
		long numero = proximoNumero(usuario.empresaId());
		OrdemServico os = ordens.save(
				OrdemServico.nova(usuario.empresaId(), numero, equipamentoId, entrada, usuario.id()));
		historico.save(HistoricoOS.interno(os, null, observacao, usuario.id()));
		return os;
	}

	@Transactional(readOnly = true)
	List<OsNaFila> listarAbertas(long empresaId) {
		return ordens.listarAbertas(empresaId, Limit.of(LIMITE_DA_FILA));
	}

	@Transactional(readOnly = true)
	OsDetalhada detalhar(long empresaId, long id) {
		OrdemServico os = ordens.findByIdAndEmpresaId(id, empresaId).orElseThrow(OrdemServicoService::naoEncontrada);
		AparelhoDaOS aparelho = ordens.buscarAparelho(os.getEquipamentoId(), empresaId).orElseThrow();
		return new OsDetalhada(os, aparelho, ordens.listarHistorico(os.getId()));
	}

	@Transactional
	OsDetalhada registrarDiagnostico(UsuarioAutenticado usuario, long id, int versao, String diagnostico,
			LocalDate previsaoEntrega) {
		OrdemServico os = travar(usuario, id, versao);
		os.registrarDiagnostico(diagnostico, previsaoEntrega);
		return concluir(usuario, os);
	}

	@Transactional
	OsDetalhada iniciarDiagnostico(UsuarioAutenticado usuario, long id, int versao, String observacao) {
		return transicionar(usuario, travar(usuario, id, versao), StatusOS.EM_DIAGNOSTICO, null, observacao);
	}

	@Transactional
	OsDetalhada concluirSemConserto(UsuarioAutenticado usuario, long id, int versao, String observacao) {
		return transicionar(usuario, travar(usuario, id, versao), StatusOS.AGUARDANDO_RETIRADA,
				ResultadoOS.SEM_CONSERTO, observacao);
	}

	@Transactional
	OsDetalhada cancelar(UsuarioAutenticado usuario, long id, int versao, String motivo) {
		if (usuario.papel() != Papel.DONO) {
			throw new ResponseStatusException(FORBIDDEN, "Só o dono cancela uma OS");
		}
		return transicionar(usuario, travar(usuario, id, versao), StatusOS.CANCELADA, null, motivo);
	}

	private OsDetalhada transicionar(UsuarioAutenticado usuario, OrdemServico os, StatusOS destino,
			ResultadoOS resultado, String observacao) {
		StatusOS anterior = os.getStatus();
		os.mudarPara(destino, resultado);
		historico.save(HistoricoOS.interno(os, anterior, observacao, usuario.id()));
		return concluir(usuario, os);
	}

	/** Grava agora para a resposta já trazer a versão nova. */
	private OsDetalhada concluir(UsuarioAutenticado usuario, OrdemServico os) {
		ordens.flush();
		AparelhoDaOS aparelho = ordens.buscarAparelho(os.getEquipamentoId(), usuario.empresaId()).orElseThrow();
		return new OsDetalhada(os, aparelho, ordens.listarHistorico(os.getId()));
	}

	private OrdemServico travar(UsuarioAutenticado usuario, long id, int versao) {
		OrdemServico os = ordens.travar(id, usuario.empresaId()).orElseThrow(OrdemServicoService::naoEncontrada);
		if (os.getVersao() != versao) {
			throw new ResponseStatusException(CONFLICT,
					"A OS foi alterada por outra pessoa enquanto você a via. Recarregue para ver a versão atual.");
		}
		return os;
	}

	/** O UPDATE trava a linha da empresa: OS da mesma loja são numeradas uma de cada vez, sem buracos. */
	private long proximoNumero(long empresaId) {
		return jdbc.sql("""
				update empresa set proximo_numero_os = proximo_numero_os + 1
				where id = :empresaId
				returning proximo_numero_os - 1""")
				.param("empresaId", empresaId)
				.query(Long.class)
				.single();
	}

	private static ResponseStatusException naoEncontrada() {
		return new ResponseStatusException(NOT_FOUND, "OS não encontrada");
	}

	record OsDetalhada(OrdemServico os, AparelhoDaOS aparelho, List<ItemHistorico> historico) {
	}

}
