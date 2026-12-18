package com.fixflow.ordemservico;

import com.fixflow.cliente.TipoEquipamento;

/** O aparelho da OS e o cliente dono dele, como aparecem na tela da OS. */
record AparelhoDaOS(Long equipamentoId, TipoEquipamento tipo, String marca, String modelo, String numeroSerie,
		Long clienteId, String clienteNome, String clienteTelefone) {
}
