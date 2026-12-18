package com.fixflow.ordemservico;

import java.time.Instant;
import java.time.LocalDate;

record OsNaFila(Long id, Long numero, StatusOS status, ResultadoOS resultado, String marca, String modelo,
		String clienteNome, Instant criadoEm, LocalDate previsaoEntrega) {
}
