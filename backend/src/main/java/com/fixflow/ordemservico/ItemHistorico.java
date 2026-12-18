package com.fixflow.ordemservico;

import java.time.Instant;

record ItemHistorico(StatusOS statusAnterior, StatusOS statusNovo, String observacao, String usuarioNome,
		Instant criadoEm) {
}
