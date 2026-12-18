package com.fixflow.empresa;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class FusoHorarioTest {

	@ParameterizedTest
	@ValueSource(strings = { "America/Sao_Paulo", "America/Manaus", "America/Noronha", "Europe/Lisbon" })
	void aceitaZonasRegionaisIana(String fuso) {
		assertThat(FusoHorario.ehValido(fuso)).isTrue();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {
			"", "-03:00", "Z", "UTC-03:00", "GMT-3", // offsets fixos
			"UTC", "GMT", "UT", "Etc/UTC", "Etc/GMT+3", // aliases e zonas de offset fixo
			"BRT", "Brazil/East", // abreviação e nome legado
			"america/sao_paulo", "America/Inexistente" // fora da forma canônica ou inexistente
	})
	void recusaOffsetsAliasesENomesForaDaLista(String fuso) {
		assertThat(FusoHorario.ehValido(fuso)).isFalse();
	}

}
