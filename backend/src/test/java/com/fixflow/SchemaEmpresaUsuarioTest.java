package com.fixflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Garantias que o próprio PostgreSQL dá às tabelas empresa e usuario.
 * Os inserts são feitos direto via JDBC, sem passar pela aplicação, para provar
 * que a regra vale mesmo se o código Java tiver um bug.
 * Cada teste roda numa transação desfeita ao final.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class SchemaEmpresaUsuarioTest {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void aceitaEmpresaEUsuarioValidosComValoresPadrao() {
		long empresaId = inserirEmpresa("Assistência Central");
		long usuarioId = inserirUsuario(empresaId, "dona@central.com", "DONO");

		Map<String, Object> empresa = jdbc.queryForMap(
				"select fuso_horario, garantia_padrao_dias, proximo_numero_os from empresa where id = ?",
				empresaId);
		assertThat(empresa)
				.containsEntry("fuso_horario", "America/Sao_Paulo")
				.containsEntry("garantia_padrao_dias", 90)
				.containsEntry("proximo_numero_os", 1L);

		Map<String, Object> usuario = jdbc.queryForMap(
				"select ativo, versao_sessao from usuario where id = ?", usuarioId);
		assertThat(usuario)
				.containsEntry("ativo", true)
				.containsEntry("versao_sessao", 0);
	}

	@Test
	void rejeitaEmailRepetidoComMaiusculasDiferentesMesmoEmOutraEmpresa() {
		long central = inserirEmpresa("Assistência Central");
		long norte = inserirEmpresa("Assistência Norte");
		inserirUsuario(central, "joao@exemplo.com", "FUNCIONARIO");

		assertViolacao(() -> inserirUsuario(norte, "JOAO@Exemplo.com", "FUNCIONARIO"), "usuario_email_uk");
	}

	@Test
	void rejeitaPapelForaDaLista() {
		long empresaId = inserirEmpresa("Assistência Central");

		assertViolacao(() -> inserirUsuario(empresaId, "ana@central.com", "ADMIN"), "usuario_papel_ck");
	}

	@Test
	void rejeitaGarantiaPadraoZero() {
		assertViolacao(() -> jdbc.update(
				"insert into empresa (nome, garantia_padrao_dias) values (?, ?)", "Assistência Central", 0),
				"empresa_garantia_padrao_dias_ck");
	}

	@Test
	void rejeitaNomeDeEmpresaSoComEspacos() {
		assertViolacao(() -> inserirEmpresa("   "), "empresa_nome_preenchido_ck");
	}

	@Test
	void rejeitaUsuarioSemEmpresa() {
		assertViolacao(() -> jdbc.update("""
				insert into usuario (empresa_id, nome, email, senha_hash, papel, deve_trocar_senha)
				values (null, 'Ana', 'ana@central.com', 'hash', 'DONO', false)
				"""),
				"\"empresa_id\"", "not-null");
	}

	private long inserirEmpresa(String nome) {
		return jdbc.queryForObject("insert into empresa (nome) values (?) returning id", Long.class, nome);
	}

	private long inserirUsuario(long empresaId, String email, String papel) {
		return jdbc.queryForObject("""
				insert into usuario (empresa_id, nome, email, senha_hash, papel, deve_trocar_senha)
				values (?, 'Usuário de teste', ?, 'hash', ?, false)
				returning id
				""", Long.class, empresaId, email, papel);
	}

	/** Confere que o banco recusou a operação pela restrição esperada, e não por outra. */
	private void assertViolacao(ThrowingCallable operacao, String... trechosDaMensagem) {
		assertThatThrownBy(operacao)
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContainingAll(trechosDaMensagem);
	}

}
