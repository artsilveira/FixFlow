package com.fixflow.ordemservico;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.ordemservico.OrdemServicoService.OsDetalhada;
import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * Rascunho, envio e decisão do orçamento. Como toda alteração da OS, começa travando a OS
 * (ADR 0004); quando só o orçamento muda, a versão da OS é incrementada à força.
 */
@Service
class OrcamentoService {

	private static final List<StatusOrcamento> DECIDIDOS = List.of(StatusOrcamento.APROVADO,
			StatusOrcamento.RECUSADO);

	private final OrdemServicoService ordens;
	private final OrcamentoRepository orcamentos;
	private final OrcamentoItemRepository itens;
	private final EntityManager entityManager;

	OrcamentoService(OrdemServicoService ordens, OrcamentoRepository orcamentos, OrcamentoItemRepository itens,
			EntityManager entityManager) {
		this.ordens = ordens;
		this.orcamentos = orcamentos;
		this.itens = itens;
		this.entityManager = entityManager;
	}

	/** Cria o rascunho, se ainda não existe, e troca seus itens. Sem diferença, nada muda. */
	@Transactional
	OsDetalhada salvarRascunho(UsuarioAutenticado usuario, long osId, int versao, String observacao,
			List<ItemOrcamento> novosItens) {
		OrdemServico os = ordens.travar(usuario, osId, versao);
		exigirQueAceiteOrcamento(os);
		Optional<Orcamento> existente = orcamentos.findByOrdemServicoIdAndStatus(os.getId(),
				StatusOrcamento.RASCUNHO);
		if (existente.isPresent() && semDiferenca(existente.get(), observacao, novosItens)) {
			return ordens.detalhar(os, usuario.empresaId());
		}
		Orcamento rascunho = existente.orElseGet(() -> orcamentos.save(
				Orcamento.rascunho(os, orcamentos.proximaVersao(os.getId()), usuario.id())));
		rascunho.alterarObservacao(observacao);
		itens.apagarDoOrcamento(rascunho.getId());
		itens.saveAll(novosItens.stream().map(item -> OrcamentoItem.de(rascunho, item)).toList());
		entityManager.lock(os, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
		return ordens.concluir(usuario, os);
	}

	/**
	 * Envia o rascunho ao cliente e leva a OS a AGUARDANDO_APROVACAO. Numa revisão, a versão decidida
	 * que valia é marcada como substituída antes do envio (modelagem, regra transacional 7).
	 */
	@Transactional
	OsDetalhada enviar(UsuarioAutenticado usuario, long osId, int versao, String observacao) {
		OrdemServico os = ordens.travar(usuario, osId, versao);
		exigirQueAceiteOrcamento(os);
		Orcamento rascunho = orcamentos.findByOrdemServicoIdAndStatus(os.getId(), StatusOrcamento.RASCUNHO)
				.orElseThrow(() -> new ResponseStatusException(CONFLICT, "Não há rascunho de orçamento para enviar"));
		if (itens.countByOrcamentoId(rascunho.getId()) == 0) {
			throw new ResponseStatusException(CONFLICT, "O orçamento precisa de pelo menos um item");
		}
		if (os.getStatus() != StatusOS.EM_DIAGNOSTICO && observacao == null) {
			throw new ResponseStatusException(BAD_REQUEST, "Informe o motivo da revisão do orçamento");
		}
		orcamentos.findByOrdemServicoIdAndSubstituidoEmIsNullAndStatusIn(os.getId(), DECIDIDOS)
				.ifPresent(vigente -> {
					vigente.substituir();
					orcamentos.flush();
				});
		rascunho.enviar();
		orcamentos.flush();
		return ordens.transicionar(usuario, os, StatusOS.AGUARDANDO_APROVACAO, null, observacao);
	}

	@Transactional
	OsDetalhada aprovar(UsuarioAutenticado usuario, long osId, long orcamentoId, int versao, CanalDecisao canal) {
		OrdemServico os = ordens.travar(usuario, osId);
		Orcamento orcamento = versaoDaOs(os, orcamentoId);
		if (jaDecidido(orcamento, StatusOrcamento.APROVADO)) {
			return ordens.detalhar(os, usuario.empresaId());
		}
		prepararDecisao(os, orcamento, versao, canal);
		orcamento.aprovar(canal, usuario.id());
		return ordens.transicionar(usuario, os, StatusOS.EM_REPARO, null, null);
	}

	@Transactional
	OsDetalhada recusar(UsuarioAutenticado usuario, long osId, long orcamentoId, int versao, CanalDecisao canal,
			String motivo) {
		OrdemServico os = ordens.travar(usuario, osId);
		Orcamento orcamento = versaoDaOs(os, orcamentoId);
		if (jaDecidido(orcamento, StatusOrcamento.RECUSADO)) {
			return ordens.detalhar(os, usuario.empresaId());
		}
		prepararDecisao(os, orcamento, versao, canal);
		orcamento.recusar(canal, usuario.id(), motivo);
		return ordens.transicionar(usuario, os, StatusOS.AGUARDANDO_RETIRADA, ResultadoOS.RECUSADO, motivo);
	}

	private static void exigirQueAceiteOrcamento(OrdemServico os) {
		if (!os.aceitaOrcamento()) {
			throw new ResponseStatusException(CONFLICT, "Nesta etapa a OS não recebe orçamento");
		}
	}

	private boolean semDiferenca(Orcamento rascunho, String observacao, List<ItemOrcamento> novosItens) {
		List<ItemOrcamento> atuais = itens.findByOrcamentoIdInOrderById(List.of(rascunho.getId())).stream()
				.map(OrcamentoItem::comoItem)
				.toList();
		return Objects.equals(rascunho.getObservacao(), observacao) && atuais.equals(novosItens);
	}

	private Orcamento versaoDaOs(OrdemServico os, long orcamentoId) {
		return orcamentos.findByIdAndOrdemServicoId(orcamentoId, os.getId())
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Orçamento não encontrado"));
	}

	/**
	 * A mesma decisão repetida (duplo clique, ou duas pessoas ao mesmo tempo) responde sucesso sem
	 * alterar nada, mesmo com a versão da tela já desatualizada.
	 */
	private static boolean jaDecidido(Orcamento orcamento, StatusOrcamento decisao) {
		return orcamento.getStatus() == decisao && orcamento.getSubstituidoEm() == null;
	}

	private static void prepararDecisao(OrdemServico os, Orcamento orcamento, int versao, CanalDecisao canal) {
		if (orcamento.getStatus() != StatusOrcamento.ENVIADO) {
			throw new ResponseStatusException(CONFLICT, "Só um orçamento enviado pode ser aprovado ou recusado");
		}
		OrdemServicoService.conferirVersao(os, versao);
		if (os.getStatus() != StatusOS.AGUARDANDO_APROVACAO) {
			throw new ResponseStatusException(CONFLICT, "A OS não está aguardando aprovação");
		}
		if (canal == CanalDecisao.LINK_PUBLICO) {
			throw new ResponseStatusException(BAD_REQUEST, "A decisão pelo link é registrada pelo próprio cliente");
		}
	}

}
