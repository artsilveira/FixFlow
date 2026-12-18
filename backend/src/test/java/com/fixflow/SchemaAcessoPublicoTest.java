package com.fixflow;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Inserts direto via JDBC: cada invariante do link público é recusada pela constraint esperada. */
@TesteIntegracao
@Transactional
class SchemaAcessoPublicoTest {

	private static final Timestamp AGORA = Timestamp.from(Instant.now());

	private static final Timestamp DAQUI_30_DIAS = Timestamp.from(Instant.now().plus(30, ChronoUnit.DAYS));

	@Autowired
	JdbcTemplate jdbc;

	private long empresaId;
	private long usuarioId;
	private long osId;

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
				values (?, 1, ?, 'RECEBIDA', 'Não liga', 'Riscos', ?) returning id
				""", Long.class, empresaId, equipamentoId, usuarioId);
	}

	@Test
	void aceitaUmAtivoEVariosRevogados() {
		assertThatCode(() -> {
			inserir(hash(1), DAQUI_30_DIAS, AGORA);
			inserir(hash(2), DAQUI_30_DIAS, AGORA);
			inserir(hash(3), DAQUI_30_DIAS, null);
		}).doesNotThrowAnyException();
	}

	@Test
	void hashTemTrintaEDoisBytes() {
		assertViolacao(() -> inserir(new byte[31], DAQUI_30_DIAS, null), "acesso_publico_token_hash_ck");
	}

	@Test
	void hashNaoSeRepete() {
		inserir(hash(1), DAQUI_30_DIAS, AGORA);
		assertViolacao(() -> inserir(hash(1), DAQUI_30_DIAS, AGORA), "acesso_publico_token_hash_uk");
	}

	@Test
	void expiraDepoisDeCriado() {
		assertViolacao(() -> inserir(hash(1), AGORA, null), "acesso_publico_expira_em_ck");
	}

	@Test
	void naoERevogadoAntesDeCriado() {
		Timestamp antes = Timestamp.from(AGORA.toInstant().minusSeconds(1));
		assertViolacao(() -> inserir(hash(1), DAQUI_30_DIAS, antes), "acesso_publico_revogado_em_ck");
	}

	@Test
	void soUmLinkAtivoPorOs() {
		inserir(hash(1), DAQUI_30_DIAS, null);
		assertViolacao(() -> inserir(hash(2), DAQUI_30_DIAS, null), "acesso_publico_ativo_uk");
	}

	private void inserir(byte[] tokenHash, Timestamp expiraEm, Timestamp revogadoEm) {
		jdbc.update("""
				insert into acesso_publico (empresa_id, ordem_servico_id, token_hash, criado_em, expira_em,
				    revogado_em, criado_por)
				values (?, ?, ?, ?, ?, ?, ?)
				""", empresaId, osId, tokenHash, AGORA, expiraEm, revogadoEm, usuarioId);
	}

	private static byte[] hash(int valor) {
		byte[] hash = new byte[32];
		hash[0] = (byte) valor;
		return hash;
	}

	private static void assertViolacao(ThrowingCallable insercao, String constraint) {
		assertThatThrownBy(insercao).isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(constraint);
	}

}
