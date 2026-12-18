package com.fixflow.ordemservico;

import static java.util.EnumSet.noneOf;
import static java.util.EnumSet.of;

import java.util.Set;

/** Estados da OS e as transições permitidas (docs/modelagem.md, seção 1). */
public enum StatusOS {

	RECEBIDA,
	EM_DIAGNOSTICO,
	AGUARDANDO_APROVACAO,
	EM_REPARO,
	AGUARDANDO_RETIRADA,
	ENTREGUE,
	CANCELADA;

	/**
	 * A saída de AGUARDANDO_RETIRADA para AGUARDANDO_APROVACAO ainda depende do resultado
	 * ser RECUSADO, regra verificada em {@link OrdemServico}.
	 */
	Set<StatusOS> destinos() {
		return switch (this) {
			case RECEBIDA -> of(EM_DIAGNOSTICO, CANCELADA);
			case EM_DIAGNOSTICO -> of(AGUARDANDO_APROVACAO, AGUARDANDO_RETIRADA, CANCELADA);
			case AGUARDANDO_APROVACAO -> of(EM_REPARO, AGUARDANDO_RETIRADA, CANCELADA);
			case EM_REPARO -> of(AGUARDANDO_APROVACAO, AGUARDANDO_RETIRADA, CANCELADA);
			case AGUARDANDO_RETIRADA -> of(AGUARDANDO_APROVACAO, ENTREGUE);
			case ENTREGUE, CANCELADA -> noneOf(StatusOS.class);
		};
	}

	boolean podeIrPara(StatusOS destino) {
		return destinos().contains(destino);
	}

	public boolean isFinal() {
		return this == ENTREGUE || this == CANCELADA;
	}

}
