package com.fixflow.ordemservico;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import com.fixflow.ordemservico.OrdemServico.EntradaDoAparelho;

class OrdemServicoTest {

	private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

	@Test
	void garantiaComecaNaDataDaEntregaEIncluiOUltimoDia() {
		OrdemServico os = reparada();

		os.entregar(Instant.parse("2026-03-01T15:00:00Z"), SAO_PAULO, 90);

		assertThat(os.getGarantiaAte()).isEqualTo(LocalDate.of(2026, 5, 30));
		assertThat(os.getGarantiaDias()).isEqualTo(90);
	}

	@Test
	void garantiaUsaADataLocalDaLojaENaoADataUtc() {
		OrdemServico os = reparada();

		// 23h de 01/03 em São Paulo já é 02/03 em UTC.
		os.entregar(Instant.parse("2026-03-02T02:00:00Z"), SAO_PAULO, 90);

		assertThat(os.getGarantiaAte()).isEqualTo(LocalDate.of(2026, 5, 30));
	}

	private static OrdemServico reparada() {
		OrdemServico os = OrdemServico.nova(1L, 1, 1L, null,
				new EntradaDoAparelho("Não liga", "Riscos", null, null), 1L);
		os.mudarPara(StatusOS.EM_DIAGNOSTICO, null);
		os.registrarDiagnostico("Tela quebrada", null);
		os.mudarPara(StatusOS.AGUARDANDO_APROVACAO, null);
		os.mudarPara(StatusOS.EM_REPARO, null);
		os.mudarPara(StatusOS.AGUARDANDO_RETIRADA, ResultadoOS.REPARADO);
		return os;
	}

}
