package com.fixflow.ordemservico;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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

	static final int LIMITE_DA_BUSCA = 50;

	private final OrdemServicoRepository ordens;
	private final HistoricoOSRepository historico;
	private final OrcamentoRepository orcamentos;
	private final OrcamentoItemRepository itens;
	private final AcessoPublicoRepository acessos;
	private final JdbcClient jdbc;

	OrdemServicoService(OrdemServicoRepository ordens, HistoricoOSRepository historico,
			OrcamentoRepository orcamentos, OrcamentoItemRepository itens, AcessoPublicoRepository acessos,
			JdbcClient jdbc) {
		this.ordens = ordens;
		this.historico = historico;
		this.orcamentos = orcamentos;
		this.itens = itens;
		this.acessos = acessos;
		this.jdbc = jdbc;
	}

	/**
	 * Contador da empresa, depois a OS, depois o histórico (modelagem, regra transacional 5).
	 * Um retorno em garantia aponta para a OS original, que precisa ser do mesmo aparelho e ter garantia.
	 */
	@Transactional
	OrdemServico abrir(UsuarioAutenticado usuario, long equipamentoId, Long osGarantiaDeId,
			EntradaDoAparelho entrada, String observacao) {
		ordens.buscarAparelho(equipamentoId, usuario.empresaId())
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Equipamento não encontrado"));
		if (osGarantiaDeId != null) {
			OrdemServico original = ordens.findByIdAndEmpresaId(osGarantiaDeId, usuario.empresaId())
					.orElseThrow(OrdemServicoService::naoEncontrada);
			if (!original.temGarantia()) {
				throw new ResponseStatusException(CONFLICT, "Só um aparelho entregue como reparado tem garantia");
			}
			if (!original.getEquipamentoId().equals(equipamentoId)) {
				throw new ResponseStatusException(CONFLICT, "A garantia é do aparelho da OS original");
			}
		}
		long numero = proximoNumero(usuario.empresaId());
		OrdemServico os = ordens.save(OrdemServico.nova(usuario.empresaId(), numero, equipamentoId, osGarantiaDeId,
				entrada, usuario.id()));
		historico.save(HistoricoOS.interno(os, null, observacao, usuario.id()));
		return os;
	}

	@Transactional(readOnly = true)
	List<OsNaFila> listarAbertas(long empresaId) {
		return ordens.listarAbertas(empresaId, Limit.of(LIMITE_DA_FILA));
	}

	/** Todas as OS dos aparelhos do cliente, inclusive as encerradas, da mais nova para a mais antiga. */
	@Transactional(readOnly = true)
	List<OsNaFila> listarDoCliente(long empresaId, long clienteId) {
		return ordens.listarDoCliente(empresaId, clienteId, Limit.of(LIMITE_DA_FILA));
	}

	/**
	 * Um termo só com dígitos (e pontuação) é o número da OS, que na etiqueta aparece como 0007,
	 * ou parte do telefone, a partir de quatro dígitos. Qualquer termo também é procurado no nome do
	 * cliente, no aparelho e no número de série.
	 */
	@Transactional(readOnly = true)
	List<OsNaFila> buscar(long empresaId, String termo) {
		String texto = termo.strip();
		String digitos = texto.replaceAll("\\D", "");
		boolean soDigitos = !digitos.isEmpty() && texto.chars().noneMatch(Character::isLetter);
		long numero = soDigitos && digitos.length() <= 12 ? Long.parseLong(digitos) : -1;
		String telefone = soDigitos && digitos.length() >= 4 ? "%" + digitos + "%" : "";
		String padrao = "%" + escaparCuringas(texto) + "%";
		return ordens.buscar(empresaId, numero, telefone, padrao, Limit.of(LIMITE_DA_BUSCA));
	}

	@Transactional(readOnly = true)
	OsDetalhada detalhar(long empresaId, long id) {
		OrdemServico os = ordens.findByIdAndEmpresaId(id, empresaId).orElseThrow(OrdemServicoService::naoEncontrada);
		return detalhar(os, empresaId);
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
	OsDetalhada concluirReparo(UsuarioAutenticado usuario, long id, int versao, String observacao) {
		return transicionar(usuario, travar(usuario, id, versao), StatusOS.AGUARDANDO_RETIRADA,
				ResultadoOS.REPARADO, observacao);
	}

	/** A garantia usa o fuso e o prazo padrão da loja no momento da entrega. A entrega revoga o link. */
	@Transactional
	OsDetalhada entregar(UsuarioAutenticado usuario, long id, int versao, String observacao) {
		OrdemServico os = travar(usuario, id, versao);
		StatusOS anterior = os.getStatus();
		ConfiguracaoDaLoja loja = configuracaoDaLoja(usuario.empresaId());
		Instant agora = Instant.now();
		os.entregar(agora, loja.fuso(), loja.garantiaPadraoDias());
		acessos.revogarDaOs(os.getId(), agora);
		historico.save(HistoricoOS.interno(os, anterior, observacao, usuario.id()));
		return concluir(usuario, os);
	}

	/** O cancelamento revoga o link. */
	@Transactional
	OsDetalhada cancelar(UsuarioAutenticado usuario, long id, int versao, String motivo) {
		if (usuario.papel() != Papel.DONO) {
			throw new ResponseStatusException(FORBIDDEN, "Só o dono cancela uma OS");
		}
		OrdemServico os = travar(usuario, id, versao);
		acessos.revogarDaOs(os.getId(), Instant.now());
		return transicionar(usuario, os, StatusOS.CANCELADA, null, motivo);
	}

	OsDetalhada transicionar(UsuarioAutenticado usuario, OrdemServico os, StatusOS destino,
			ResultadoOS resultado, String observacao) {
		StatusOS anterior = os.getStatus();
		os.mudarPara(destino, resultado);
		historico.save(HistoricoOS.interno(os, anterior, observacao, usuario.id()));
		return concluir(usuario, os);
	}

	/** Grava agora para a resposta já trazer a versão nova. */
	OsDetalhada concluir(UsuarioAutenticado usuario, OrdemServico os) {
		ordens.flush();
		return detalhar(os, usuario.empresaId());
	}

	OsDetalhada detalhar(OrdemServico os, long empresaId) {
		AparelhoDaOS aparelho = ordens.buscarAparelho(os.getEquipamentoId(), empresaId).orElseThrow();
		LinkPublico link = acessos.findByOrdemServicoIdAndRevogadoEmIsNull(os.getId())
				.filter(acesso -> acesso.valeEm(Instant.now()))
				.map(LinkPublico::de)
				.orElse(null);
		return new OsDetalhada(os, aparelho, ordens.listarHistorico(os.getId()), orcamentosDa(os),
				retornoEmGarantia(os, empresaId), link);
	}

	/** Dentro do prazo se a data local da abertura do retorno não passa do último dia coberto. */
	private RetornoEmGarantia retornoEmGarantia(OrdemServico os, long empresaId) {
		if (os.getOsGarantiaDeId() == null) {
			return null;
		}
		OrdemServico original = ordens.findByIdAndEmpresaId(os.getOsGarantiaDeId(), empresaId).orElseThrow();
		LocalDate abertura = os.getCriadoEm().atZone(configuracaoDaLoja(empresaId).fuso()).toLocalDate();
		return new RetornoEmGarantia(original.getId(), original.getNumero(), original.getGarantiaAte(),
				!abertura.isAfter(original.getGarantiaAte()));
	}

	private ConfiguracaoDaLoja configuracaoDaLoja(long empresaId) {
		return jdbc.sql("select fuso_horario, garantia_padrao_dias from empresa where id = :empresaId")
				.param("empresaId", empresaId)
				.query((linha, numero) -> new ConfiguracaoDaLoja(ZoneId.of(linha.getString("fuso_horario")),
						linha.getInt("garantia_padrao_dias")))
				.single();
	}

	/** Versões da mais nova para a mais antiga, cada uma com seus itens. */
	private List<OrcamentoDaOS> orcamentosDa(OrdemServico os) {
		List<Orcamento> versoes = orcamentos.findByOrdemServicoIdOrderByNumeroVersaoDesc(os.getId());
		Map<Long, List<ItemOrcamento>> itensPorVersao = itens
				.findByOrcamentoIdInOrderById(versoes.stream().map(Orcamento::getId).toList()).stream()
				.collect(Collectors.groupingBy(OrcamentoItem::getOrcamentoId,
						Collectors.mapping(OrcamentoItem::comoItem, Collectors.toList())));
		return versoes.stream()
				.map(versao -> OrcamentoDaOS.de(versao, itensPorVersao.getOrDefault(versao.getId(), List.of())))
				.toList();
	}

	OrdemServico travar(UsuarioAutenticado usuario, long id, int versao) {
		OrdemServico os = travar(usuario, id);
		conferirVersao(os, versao);
		return os;
	}

	/** Trava sem conferir a versão, para os caminhos que precisam olhar o estado antes. */
	OrdemServico travar(UsuarioAutenticado usuario, long id) {
		return ordens.travar(id, usuario.empresaId()).orElseThrow(OrdemServicoService::naoEncontrada);
	}

	static void conferirVersao(OrdemServico os, int versao) {
		if (os.getVersao() != versao) {
			throw new ResponseStatusException(CONFLICT,
					"A OS foi alterada por outra pessoa enquanto você a via. Recarregue para ver a versão atual.");
		}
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

	private static String escaparCuringas(String texto) {
		return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	record OsDetalhada(OrdemServico os, AparelhoDaOS aparelho, List<ItemHistorico> historico,
			List<OrcamentoDaOS> orcamentos, RetornoEmGarantia retornoEmGarantia, LinkPublico linkPublico) {
	}

	private record ConfiguracaoDaLoja(ZoneId fuso, int garantiaPadraoDias) {
	}

}
