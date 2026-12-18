package com.fixflow.ordemservico;

/** Por que a OS chegou a AGUARDANDO_RETIRADA: recusa e "sem conserto" não são estados. */
public enum ResultadoOS {
	REPARADO, RECUSADO, SEM_CONSERTO
}
