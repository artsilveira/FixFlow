package com.fixflow;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inserts direto via JDBC, sem a aplicação: cada invariante de estado da OS e do histórico
 * é recusada pela constraint esperada, inclusive nos casos com NULL.
 */
@TesteIntegracao
@Transactional
class SchemaOrdemServicoTest {

	private static final Timestamp AGORA = Timestamp.from(Instant.now());
	private static final Date DATA = Date.valueOf(LocalDate.of(2026, 3, 1));

	@Autowired
	JdbcTemplate jdbc;

	private long empresaId;
	private long usuarioId;
	private long equipamentoId;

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
		equipamentoId = jdbc.queryForObject("""
				insert into equipamento (empresa_id, cliente_id, tipo, marca, modelo)
				values (?, ?, 'CELULAR', 'Apple', 'iPhone 12') returning id
				""", Long.class, empresaId, clienteId);
	}

	@Test
	void aceitaCadaEstadoComOsCamposQueEleExige() {
		assertThatCode(() -> {
			inserirOs(Map.of("status", "RECEBIDA"));
			inserirOs(Map.of("status", "AGUARDANDO_APROVACAO", "diagnostico", "Tela quebrada"));
			inserirOs(Map.of("status", "AGUARDANDO_RETIRADA", "diagnostico", "Placa", "resultado", "SEM_CONSERTO"));
			inserirOs(entregueReparada());
			inserirOs(Map.of("status", "ENTREGUE", "diagnostico", "Placa", "resultado", "RECUSADO",
					"entregue_em", AGORA));
			inserirOs(Map.of("status", "CANCELADA"));
		}).doesNotThrowAnyException();
	}

	@Test
	void resultadoSoNosEstadosDeRetiradaEEntrega() {
		assertViolacao(() -> inserirOs(Map.of("status", "EM_REPARO", "diagnostico", "Tela", "resultado", "REPARADO")),
				"ordem_servico_resultado_ck");
	}

	@Test
	void aguardandoRetiradaExigeResultado() {
		assertViolacao(() -> inserirOs(Map.of("status", "AGUARDANDO_RETIRADA", "diagnostico", "Tela")),
				"ordem_servico_resultado_ck");
	}

	@Test
	void entregueExigeDataDeEntrega() {
		Map<String, Object> semData = new LinkedHashMap<>(entregueReparada());
		semData.remove("entregue_em");
		assertViolacao(() -> inserirOs(semData), "ordem_servico_entregue_em_ck");
	}

	@Test
	void dataDeEntregaSoQuandoEntregue() {
		assertViolacao(() -> inserirOs(Map.of("status", "RECEBIDA", "entregue_em", AGORA)),
				"ordem_servico_entregue_em_ck");
	}

	@Test
	void entregueReparadaExigeGarantia() {
		Map<String, Object> semGarantia = new LinkedHashMap<>(entregueReparada());
		semGarantia.remove("garantia_dias");
		assertViolacao(() -> inserirOs(semGarantia), "ordem_servico_garantia_dias_ck");
	}

	@Test
	void garantiaSoQuandoReparada() {
		assertViolacao(() -> inserirOs(Map.of("status", "ENTREGUE", "diagnostico", "Placa", "resultado", "RECUSADO",
				"entregue_em", AGORA, "garantia_ate", DATA)), "ordem_servico_garantia_ate_ck");
	}

	@Test
	void garantiaPositiva() {
		Map<String, Object> zero = new LinkedHashMap<>(entregueReparada());
		zero.put("garantia_dias", 0);
		assertViolacao(() -> inserirOs(zero), "ordem_servico_garantia_dias_positivo_ck");
	}

	@Test
	void diagnosticoObrigatorioDepoisDoDiagnostico() {
		assertViolacao(() -> inserirOs(Map.of("status", "EM_REPARO")), "ordem_servico_diagnostico_ck");
	}

	@Test
	void diagnosticoSoComEspacosNaoConta() {
		assertViolacao(() -> inserirOs(Map.of("status", "EM_REPARO", "diagnostico", "   ")),
				"ordem_servico_diagnostico_ck");
	}

	@Test
	void resultadoForaDaLista() {
		assertViolacao(() -> inserirOs(Map.of("status", "AGUARDANDO_RETIRADA", "diagnostico", "Tela",
				"resultado", "PERDIDO")), "ordem_servico_resultado_valor_ck");
	}

	@Test
	void numeroUnicoNaEmpresa() {
		inserirOs(Map.of("numero", 7));
		assertViolacao(() -> inserirOs(Map.of("numero", 7)), "ordem_servico_numero_uk");
	}

	@Test
	void equipamentoDeOutraEmpresa() {
		long outraEmpresa = jdbc.queryForObject("insert into empresa (nome) values ('Norte') returning id",
				Long.class);
		assertViolacao(() -> jdbc.update("""
				insert into ordem_servico (empresa_id, numero, equipamento_id, status, defeito_relatado,
				    estado_entrada, criado_por)
				values (?, 1, ?, 'RECEBIDA', 'Não liga', 'Riscos', ?)
				""", outraEmpresa, equipamentoId, usuarioId), "ordem_servico_equipamento_fk");
	}

	@Test
	void osNaoEGarantiaDeSiMesma() {
		long id = inserirOs(Map.of());
		assertViolacao(() -> jdbc.update("update ordem_servico set os_garantia_de_id = id where id = ?", id),
				"ordem_servico_garantia_de_si_ck");
	}

	@Test
	void historicoDeCriacaoNaoTemStatusAnterior() {
		long os = inserirOs(Map.of());
		assertViolacao(() -> inserirHistorico(os, "EM_DIAGNOSTICO", "RECEBIDA", null), "historico_os_criacao_ck");
	}

	@Test
	void historicoRegistraMudancaDeStatus() {
		long os = inserirOs(Map.of());
		assertViolacao(() -> inserirHistorico(os, "EM_DIAGNOSTICO", "EM_DIAGNOSTICO", null), "historico_os_mudanca_ck");
	}

	@Test
	void cancelamentoExigeObservacao() {
		long os = inserirOs(Map.of());
		assertViolacao(() -> inserirHistorico(os, "RECEBIDA", "CANCELADA", " "), "historico_os_observacao_ck");
	}

	@Test
	void novoOrcamentoDepoisDoReparoExigeObservacao() {
		long os = inserirOs(Map.of());
		assertViolacao(() -> inserirHistorico(os, "EM_REPARO", "AGUARDANDO_APROVACAO", null),
				"historico_os_observacao_ck");
	}

	@Test
	void acaoInternaTemUsuarioELinkPublicoNao() {
		long os = inserirOs(Map.of());
		assertViolacao(() -> jdbc.update("""
				insert into historico_os (empresa_id, ordem_servico_id, status_anterior, status_novo, origem)
				values (?, ?, 'RECEBIDA', 'EM_DIAGNOSTICO', 'INTERNO')
				""", empresaId, os), "historico_os_usuario_origem_ck");
	}

	@Test
	void historicoNaoPodeSerAlterado() {
		long os = inserirOs(Map.of());
		inserirHistorico(os, null, "RECEBIDA", null);
		assertThatThrownBy(() -> jdbc.update("update historico_os set observacao = 'outra' where ordem_servico_id = ?", os))
				.hasMessageContaining("somente inserções");
	}

	@Test
	void historicoNaoPodeSerApagado() {
		long os = inserirOs(Map.of());
		inserirHistorico(os, null, "RECEBIDA", null);
		assertThatThrownBy(() -> jdbc.update("delete from historico_os where ordem_servico_id = ?", os))
				.hasMessageContaining("somente inserções");
	}

	private Map<String, Object> entregueReparada() {
		return Map.of("status", "ENTREGUE", "diagnostico", "Tela", "resultado", "REPARADO", "entregue_em", AGORA,
				"garantia_dias", 90, "garantia_ate", DATA);
	}

	private int proximoNumero = 1;

	/** Insere uma OS com valores válidos para RECEBIDA, trocados pelas colunas informadas. */
	private long inserirOs(Map<String, Object> colunas) {
		Map<String, Object> valores = new LinkedHashMap<>();
		valores.put("empresa_id", empresaId);
		valores.put("numero", 1000 + proximoNumero++);
		valores.put("equipamento_id", equipamentoId);
		valores.put("status", "RECEBIDA");
		valores.put("defeito_relatado", "Não liga");
		valores.put("estado_entrada", "Riscos na tampa");
		valores.put("criado_por", usuarioId);
		valores.putAll(colunas);
		String sql = "insert into ordem_servico (" + String.join(", ", valores.keySet()) + ") values ("
				+ String.join(", ", valores.keySet().stream().map(coluna -> "?").toList()) + ") returning id";
		return jdbc.queryForObject(sql, Long.class, valores.values().toArray());
	}

	private void inserirHistorico(long os, String anterior, String novo, String observacao) {
		jdbc.update("""
				insert into historico_os (empresa_id, ordem_servico_id, status_anterior, status_novo, observacao,
				    usuario_id, origem)
				values (?, ?, ?, ?, ?, ?, 'INTERNO')
				""", empresaId, os, anterior, novo, observacao, usuarioId);
	}

	private void assertViolacao(ThrowingCallable operacao, String... trechosDaMensagem) {
		assertThatThrownBy(operacao)
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContainingAll(trechosDaMensagem);
	}

}
