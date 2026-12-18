package com.fixflow;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Inserts direto via JDBC, sem a aplicação, para provar que as regras valem no próprio banco. */
@TesteIntegracao
@Transactional
class SchemaClienteEquipamentoTest {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void rejeitaEquipamentoDeClienteDeOutraEmpresa() {
		long central = inserirEmpresa();
		long norte = inserirEmpresa();
		long clienteDaCentral = inserirCliente(central, "11988887777");

		assertViolacao(() -> inserirEquipamento(norte, clienteDaCentral, "CELULAR"), "equipamento_cliente_fk");
	}

	@Test
	void rejeitaTelefoneComFormatacao() {
		long empresaId = inserirEmpresa();

		assertViolacao(() -> inserirCliente(empresaId, "(11) 98888-7777"), "cliente_telefone_ck");
	}

	@Test
	void rejeitaTelefoneSemDdd() {
		long empresaId = inserirEmpresa();

		assertViolacao(() -> inserirCliente(empresaId, "988887777"), "cliente_telefone_ck");
	}

	@Test
	void rejeitaTipoDeEquipamentoForaDaLista() {
		long empresaId = inserirEmpresa();
		long clienteId = inserirCliente(empresaId, "11988887777");

		assertViolacao(() -> inserirEquipamento(empresaId, clienteId, "GELADEIRA"), "equipamento_tipo_ck");
	}

	@Test
	void rejeitaEmailDeClienteSoComEspacos() {
		long empresaId = inserirEmpresa();

		assertViolacao(() -> jdbc.update(
				"insert into cliente (empresa_id, nome, telefone, email) values (?, 'Maria', '11988887777', '  ')",
				empresaId), "cliente_email_preenchido_ck");
	}

	private long inserirEmpresa() {
		return jdbc.queryForObject("insert into empresa (nome) values ('Assistência') returning id", Long.class);
	}

	private long inserirCliente(long empresaId, String telefone) {
		return jdbc.queryForObject(
				"insert into cliente (empresa_id, nome, telefone) values (?, 'Maria', ?) returning id",
				Long.class, empresaId, telefone);
	}

	private long inserirEquipamento(long empresaId, long clienteId, String tipo) {
		return jdbc.queryForObject("""
				insert into equipamento (empresa_id, cliente_id, tipo, marca, modelo)
				values (?, ?, ?, 'Samsung', 'Galaxy A54')
				returning id
				""", Long.class, empresaId, clienteId, tipo);
	}

	private void assertViolacao(ThrowingCallable operacao, String... trechosDaMensagem) {
		assertThatThrownBy(operacao)
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContainingAll(trechosDaMensagem);
	}

}
