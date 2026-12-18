package com.fixflow;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Inserts direto via JDBC: cada invariante do orçamento é recusada pela constraint esperada. */
@TesteIntegracao
@Transactional
class SchemaOrcamentoTest {

	private static final Timestamp AGORA = Timestamp.from(Instant.now());

	@Autowired
	JdbcTemplate jdbc;

	private long empresaId;
	private long usuarioId;
	private long osId;
	private int proximaVersao = 1;

	@BeforeEach
	void dadosBase() {
		empresaId = jdbc.queryForObject("insert into empresa (nome) values ('Central') returning id", Long.class);
		usuarioId = jdbc.queryForObject("""
				insert into usuario (empresa_id, nome, email, senha_hash, papel, deve_trocar_senha)
				values (?, 'Ana', gen_random_uuid() || '@teste.com', 'hash', 'DONO', false) returning id
				""", Long.class, empresaId);
		long clienteId = jdbc.queryForObject(
				"insert into cliente (empresa_id, nome, telefone) values (?, 'Maria', '11988887777') returning id",
				Long.class, empresaId);
		long equipamentoId = jdbc.queryForObject("""
				insert into equipamento (empresa_id, cliente_id, tipo, marca, modelo)
				values (?, ?, 'CELULAR', 'Apple', 'iPhone 12') returning id
				""", Long.class, empresaId, clienteId);
		osId = jdbc.queryForObject("""
				insert into ordem_servico (empresa_id, numero, equipamento_id, status, defeito_relatado,
				    estado_entrada, criado_por)
				values (?, 1, ?, 'EM_DIAGNOSTICO', 'Não liga', 'Riscos', ?) returning id
				""", Long.class, empresaId, equipamentoId, usuarioId);
	}

	@Test
	void aceitaCadaStatusComOsCamposQueEleExige() {
		assertThatCode(() -> {
			inserir(aprovado());
			inserir(Map.of("status", "RECUSADO", "enviado_em", AGORA, "decidido_em", AGORA,
					"canal_decisao", "LINK_PUBLICO", "motivo_recusa", "Caro", "substituido_em", AGORA));
			inserir(Map.of("status", "RASCUNHO"));
		}).doesNotThrowAnyException();
	}

	@Test
	void rascunhoNaoTemDataDeEnvio() {
		assertViolacao(() -> inserir(Map.of("status", "RASCUNHO", "enviado_em", AGORA)), "orcamento_enviado_em_ck");
	}

	@Test
	void enviadoExigeDataDeEnvio() {
		assertViolacao(() -> inserir(Map.of("status", "ENVIADO")), "orcamento_enviado_em_ck");
	}

	@Test
	void decididoExigeDataDeDecisao() {
		assertViolacao(() -> inserir(Map.of("status", "APROVADO", "enviado_em", AGORA)), "orcamento_decidido_em_ck");
	}

	@Test
	void decisaoExigeCanal() {
		Map<String, Object> semCanal = new LinkedHashMap<>(aprovado());
		semCanal.remove("canal_decisao");
		assertViolacao(() -> inserir(semCanal), "orcamento_canal_ck");
	}

	@Test
	void decisaoNoBalcaoExigeQuemRegistrou() {
		Map<String, Object> semUsuario = new LinkedHashMap<>(aprovado());
		semUsuario.remove("decisao_registrada_por");
		assertViolacao(() -> inserir(semUsuario), "orcamento_decisao_por_ck");
	}

	@Test
	void decisaoPeloLinkNaoTemUsuario() {
		assertViolacao(() -> inserir(Map.of("status", "APROVADO", "enviado_em", AGORA, "decidido_em", AGORA,
				"canal_decisao", "LINK_PUBLICO", "decisao_registrada_por", usuarioId)), "orcamento_decisao_por_ck");
	}

	@Test
	void motivoDeRecusaSoNaRecusa() {
		Map<String, Object> comMotivo = new LinkedHashMap<>(aprovado());
		comMotivo.put("motivo_recusa", "Caro");
		assertViolacao(() -> inserir(comMotivo), "orcamento_motivo_recusa_ck");
	}

	@Test
	void soVersaoDecididaESubstituida() {
		assertViolacao(() -> inserir(Map.of("status", "ENVIADO", "enviado_em", AGORA, "substituido_em", AGORA)),
				"orcamento_substituido_ck");
	}

	@Test
	void umOrcamentoEmAbertoPorOs() {
		inserir(Map.of("status", "RASCUNHO"));
		assertViolacao(() -> inserir(Map.of("status", "ENVIADO", "enviado_em", AGORA)), "orcamento_em_aberto_uk");
	}

	@Test
	void umAprovadoVigentePorOs() {
		inserir(aprovado());
		assertViolacao(() -> inserir(aprovado()), "orcamento_aprovado_vigente_uk");
	}

	@Test
	void aprovadoSubstituidoNaoContaComoVigente() {
		Map<String, Object> substituido = new LinkedHashMap<>(aprovado());
		substituido.put("substituido_em", AGORA);
		assertThatCode(() -> {
			inserir(substituido);
			inserir(aprovado());
		}).doesNotThrowAnyException();
	}

	@Test
	void itemGratuitoEhAceito() {
		long orcamento = inserir(Map.of("status", "RASCUNHO"));
		assertThatCode(() -> inserirItem(orcamento, "SERVICO", "Mão de obra", 1, "0.00"))
				.doesNotThrowAnyException();
	}

	@Test
	void itemTemQuantidadePositiva() {
		long orcamento = inserir(Map.of("status", "RASCUNHO"));
		assertViolacao(() -> inserirItem(orcamento, "PECA", "Tela", 0, "100.00"), "orcamento_item_quantidade_ck");
	}

	@Test
	void itemNaoTemValorNegativo() {
		long orcamento = inserir(Map.of("status", "RASCUNHO"));
		assertViolacao(() -> inserirItem(orcamento, "PECA", "Tela", 1, "-1.00"), "orcamento_item_valor_ck");
	}

	@Test
	void itemExigeDescricao() {
		long orcamento = inserir(Map.of("status", "RASCUNHO"));
		assertViolacao(() -> inserirItem(orcamento, "PECA", "  ", 1, "10.00"), "orcamento_item_descricao_ck");
	}

	private Map<String, Object> aprovado() {
		return Map.of("status", "APROVADO", "enviado_em", AGORA, "decidido_em", AGORA, "canal_decisao", "BALCAO",
				"decisao_registrada_por", usuarioId);
	}

	/** Insere um orçamento na OS base, com as colunas informadas e a próxima versão. */
	private long inserir(Map<String, Object> colunas) {
		Map<String, Object> valores = new LinkedHashMap<>();
		valores.put("empresa_id", empresaId);
		valores.put("ordem_servico_id", osId);
		valores.put("numero_versao", proximaVersao++);
		valores.put("criado_por", usuarioId);
		valores.putAll(colunas);
		String sql = "insert into orcamento (" + String.join(", ", valores.keySet()) + ") values ("
				+ String.join(", ", valores.keySet().stream().map(coluna -> "?").toList()) + ") returning id";
		return jdbc.queryForObject(sql, Long.class, valores.values().toArray());
	}

	private void inserirItem(long orcamentoId, String tipo, String descricao, int quantidade, String valor) {
		jdbc.update("""
				insert into orcamento_item (empresa_id, orcamento_id, tipo, descricao, quantidade, valor_unitario)
				values (?, ?, ?, ?, ?, ?::numeric)
				""", empresaId, orcamentoId, tipo, descricao, quantidade, valor);
	}

	private void assertViolacao(ThrowingCallable operacao, String... trechosDaMensagem) {
		assertThatThrownBy(operacao)
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContainingAll(trechosDaMensagem);
	}

}
