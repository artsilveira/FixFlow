package com.fixflow.empresa;

import java.time.ZoneId;
import java.util.Set;

/**
 * Regras do fuso horário da empresa. O fuso define as datas locais da loja,
 * como o fim da garantia, e por isso precisa ser uma zona regional: um offset
 * fixo (-03:00, Etc/GMT+3) não acompanha mudanças de horário da região.
 */
final class FusoHorario {

	static final String PADRAO = "America/Sao_Paulo";

	/** Áreas geográficas do banco de dados IANA. Exclui Etc/ e nomes legados como Brazil/East. */
	private static final Set<String> AREAS_IANA = Set.of(
			"Africa", "America", "Antarctica", "Arctic", "Asia",
			"Atlantic", "Australia", "Europe", "Indian", "Pacific");

	private FusoHorario() {
	}

	/**
	 * Aceita apenas identificadores no formato Área/Local, escritos exatamente
	 * como na lista de zonas suportadas pelo Java (por exemplo America/Sao_Paulo).
	 */
	static boolean ehValido(String fuso) {
		if (fuso == null || !ZoneId.getAvailableZoneIds().contains(fuso)) {
			return false;
		}
		int barra = fuso.indexOf('/');
		return barra > 0 && AREAS_IANA.contains(fuso.substring(0, barra));
	}

}
