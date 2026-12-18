package com.fixflow.ordemservico;

import org.springframework.data.repository.Repository;

/** Só insere: o histórico nunca é alterado nem apagado. */
interface HistoricoOSRepository extends Repository<HistoricoOS, Long> {

	HistoricoOS save(HistoricoOS historico);

}
