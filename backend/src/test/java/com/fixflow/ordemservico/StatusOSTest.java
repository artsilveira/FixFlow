package com.fixflow.ordemservico;

import static com.fixflow.ordemservico.StatusOS.AGUARDANDO_APROVACAO;
import static com.fixflow.ordemservico.StatusOS.AGUARDANDO_RETIRADA;
import static com.fixflow.ordemservico.StatusOS.CANCELADA;
import static com.fixflow.ordemservico.StatusOS.EM_DIAGNOSTICO;
import static com.fixflow.ordemservico.StatusOS.EM_REPARO;
import static com.fixflow.ordemservico.StatusOS.ENTREGUE;
import static com.fixflow.ordemservico.StatusOS.RECEBIDA;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Todos os 49 pares (de, para), conferidos contra a tabela de transições da modelagem. */
class StatusOSTest {

	private static final Map<StatusOS, Set<StatusOS>> PERMITIDAS = Map.of(
			RECEBIDA, Set.of(EM_DIAGNOSTICO, CANCELADA),
			EM_DIAGNOSTICO, Set.of(AGUARDANDO_APROVACAO, AGUARDANDO_RETIRADA, CANCELADA),
			AGUARDANDO_APROVACAO, Set.of(EM_REPARO, AGUARDANDO_RETIRADA, CANCELADA),
			EM_REPARO, Set.of(AGUARDANDO_APROVACAO, AGUARDANDO_RETIRADA, CANCELADA),
			AGUARDANDO_RETIRADA, Set.of(AGUARDANDO_APROVACAO, ENTREGUE),
			ENTREGUE, Set.of(),
			CANCELADA, Set.of());

	static Stream<Arguments> pares() {
		return Arrays.stream(StatusOS.values())
				.flatMap(de -> Arrays.stream(StatusOS.values()).map(para -> Arguments.of(de, para)));
	}

	@ParameterizedTest(name = "{0} -> {1}")
	@MethodSource("pares")
	void transicaoSegueATabela(StatusOS de, StatusOS para) {
		assertThat(de.podeIrPara(para)).isEqualTo(PERMITIDAS.get(de).contains(para));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("estados")
	void soEntregueECanceladaSaoFinais(StatusOS status) {
		assertThat(status.isFinal()).isEqualTo(PERMITIDAS.get(status).isEmpty());
	}

	static Stream<StatusOS> estados() {
		return Arrays.stream(StatusOS.values());
	}

}
