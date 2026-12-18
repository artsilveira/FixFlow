package com.fixflow.ordemservico;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fixflow.ordemservico.OrdemServicoService.OsDetalhada;
import com.fixflow.seguranca.UsuarioAutenticado;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * Link de acompanhamento que a loja manda ao cliente (modelagem, "Link público"). O token tem 32 bytes
 * aleatórios e só aparece na geração; o banco guarda o SHA-256. Gerar e revogar travam a OS.
 */
@Service
class LinkPublicoService {

	static final Duration VALIDADE = Duration.ofDays(30);

	private static final int BYTES_DO_TOKEN = 32;

	private static final SecureRandom ALEATORIO = new SecureRandom();

	private final OrdemServicoService ordens;
	private final AcessoPublicoRepository acessos;
	private final OrdemServicoRepository ordensRepository;
	private final EntityManager entityManager;
	private final JdbcClient jdbc;

	LinkPublicoService(OrdemServicoService ordens, AcessoPublicoRepository acessos,
			OrdemServicoRepository ordensRepository, EntityManager entityManager, JdbcClient jdbc) {
		this.ordens = ordens;
		this.acessos = acessos;
		this.ordensRepository = ordensRepository;
		this.entityManager = entityManager;
		this.jdbc = jdbc;
	}

	/** Revoga o link anterior antes de criar o novo (modelagem, regra transacional 9). */
	@Transactional
	LinkGerado gerar(UsuarioAutenticado usuario, long osId, int versao) {
		OrdemServico os = ordens.travar(usuario, osId, versao);
		if (os.getStatus().isFinal()) {
			throw new ResponseStatusException(CONFLICT, "Uma OS encerrada não tem link de acompanhamento");
		}
		Instant agora = Instant.now();
		acessos.revogarDaOs(os.getId(), agora);
		String token = novoToken();
		acessos.save(AcessoPublico.novo(os, sha256(token), agora, agora.plus(VALIDADE), usuario.id()));
		entityManager.lock(os, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
		return new LinkGerado(token, ordens.concluir(usuario, os));
	}

	/** Sem link ativo, nada muda. */
	@Transactional
	OsDetalhada revogar(UsuarioAutenticado usuario, long osId, int versao) {
		OrdemServico os = ordens.travar(usuario, osId, versao);
		if (acessos.revogarDaOs(os.getId(), Instant.now()) > 0) {
			entityManager.lock(os, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
		}
		return ordens.concluir(usuario, os);
	}

	/** Token malformado, desconhecido, vencido ou revogado: sempre o mesmo 404. */
	@Transactional(readOnly = true)
	PaginaDeAcompanhamento consultar(String token) {
		AcessoPublico acesso = acessos.findByTokenHash(sha256(token))
				.filter(encontrado -> encontrado.valeEm(Instant.now()))
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
		OrdemServico os = ordensRepository.findByIdAndEmpresaId(acesso.getOrdemServicoId(), acesso.getEmpresaId())
				.orElseThrow();
		OsDetalhada detalhe = ordens.detalhar(os, acesso.getEmpresaId());
		String loja = jdbc.sql("select nome from empresa where id = :empresaId")
				.param("empresaId", acesso.getEmpresaId())
				.query(String.class)
				.single();
		OrcamentoDaPagina orcamento = detalhe.orcamentos().stream()
				.filter(versao -> versao.status() != StatusOrcamento.RASCUNHO && versao.substituidoEm() == null)
				.findFirst()
				.map(OrcamentoDaPagina::de)
				.orElse(null);
		return new PaginaDeAcompanhamento(loja, os.getNumero(), detalhe.aparelho().marca(),
				detalhe.aparelho().modelo(), os.getStatus(), os.getResultado(), os.getPrevisaoEntrega(), orcamento);
	}

	private static String novoToken() {
		byte[] bytes = new byte[BYTES_DO_TOKEN];
		ALEATORIO.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** Qualquer texto vira um hash de 32 bytes, então um token malformado só não é encontrado. */
	private static byte[] sha256(String token) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	record LinkGerado(String token, OsDetalhada os) {
	}

	/** O que o cliente vê pelo link: nenhum dado pessoal, só a loja, o aparelho, a situação e o orçamento. */
	record PaginaDeAcompanhamento(String loja, Long numero, String marca, String modelo, StatusOS status,
			ResultadoOS resultado, LocalDate previsaoEntrega, OrcamentoDaPagina orcamento) {
	}

	record OrcamentoDaPagina(int numeroVersao, StatusOrcamento status, String observacao, List<ItemOrcamento> itens,
			BigDecimal total) {

		static OrcamentoDaPagina de(OrcamentoDaOS versao) {
			return new OrcamentoDaPagina(versao.numeroVersao(), versao.status(), versao.observacao(), versao.itens(),
					versao.total());
		}

	}

}
