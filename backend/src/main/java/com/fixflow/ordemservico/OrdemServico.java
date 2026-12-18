package com.fixflow.ordemservico;

import static org.springframework.http.HttpStatus.CONFLICT;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

/**
 * Defeito relatado, estado de entrada e acessórios são o retrato da chegada do aparelho
 * e não mudam depois da criação.
 */
@Entity
public class OrdemServico {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long empresaId;

	@Column(updatable = false)
	private Long numero;

	@Column(updatable = false)
	private Long equipamentoId;

	@Enumerated(EnumType.STRING)
	private StatusOS status;

	@Enumerated(EnumType.STRING)
	private ResultadoOS resultado;

	@Column(updatable = false)
	private String defeitoRelatado;

	@Column(updatable = false)
	private String estadoEntrada;

	@Column(updatable = false)
	private String acessorios;

	private String diagnostico;

	private LocalDate previsaoEntrega;

	/** A OS original, quando esta é um retorno em garantia. */
	@Column(updatable = false)
	private Long osGarantiaDeId;

	private Integer garantiaDias;

	/** Último dia coberto, inclusive, na data local da loja. */
	private LocalDate garantiaAte;

	private Instant entregueEm;

	@Column(updatable = false)
	private Long criadoPor;

	@Column(updatable = false)
	private Instant criadoEm;

	private Instant atualizadoEm;

	@Version
	private int versao;

	protected OrdemServico() {
	}

	static OrdemServico nova(Long empresaId, long numero, Long equipamentoId, Long osGarantiaDeId,
			EntradaDoAparelho entrada, Long criadoPor) {
		OrdemServico os = new OrdemServico();
		os.empresaId = empresaId;
		os.numero = numero;
		os.equipamentoId = equipamentoId;
		os.osGarantiaDeId = osGarantiaDeId;
		os.status = StatusOS.RECEBIDA;
		os.defeitoRelatado = entrada.defeitoRelatado();
		os.estadoEntrada = entrada.estadoEntrada();
		os.acessorios = entrada.acessorios();
		os.previsaoEntrega = entrada.previsaoEntrega();
		os.criadoPor = criadoPor;
		os.criadoEm = Instant.now();
		os.atualizadoEm = os.criadoEm;
		return os;
	}

	/**
	 * Muda o status, se a transição for permitida. {@code resultado} só é aceito na ida para
	 * AGUARDANDO_RETIRADA; nos outros destinos, o resultado é mantido em ENTREGUE e limpo nos demais.
	 */
	void mudarPara(StatusOS destino, ResultadoOS novoResultado) {
		if (!status.podeIrPara(destino)) {
			throw new ResponseStatusException(CONFLICT,
					"A OS não pode passar de %s para %s".formatted(status, destino));
		}
		if (status == StatusOS.AGUARDANDO_RETIRADA && destino == StatusOS.AGUARDANDO_APROVACAO
				&& resultado != ResultadoOS.RECUSADO) {
			throw new ResponseStatusException(CONFLICT, "Só uma OS com orçamento recusado recebe novo orçamento");
		}
		if ((destino == StatusOS.AGUARDANDO_RETIRADA) != (novoResultado != null)) {
			throw new IllegalArgumentException("Resultado informado só na ida para AGUARDANDO_RETIRADA");
		}
		if (novoResultado != null && !resultadoPossivel(novoResultado)) {
			throw new ResponseStatusException(CONFLICT, "Resultado %s não se aplica a uma OS em %s"
					.formatted(novoResultado, status));
		}
		if (destino != StatusOS.CANCELADA && destino != StatusOS.RECEBIDA && destino != StatusOS.EM_DIAGNOSTICO
				&& diagnostico == null) {
			throw new ResponseStatusException(CONFLICT, "Registre o diagnóstico antes de avançar a OS");
		}
		status = destino;
		resultado = switch (destino) {
			case AGUARDANDO_RETIRADA -> novoResultado;
			case ENTREGUE -> resultado;
			default -> null;
		};
		atualizadoEm = Instant.now();
	}

	/** Sem conserto vem do diagnóstico ou do reparo; recusa, da aprovação; reparado, só do reparo. */
	private boolean resultadoPossivel(ResultadoOS novoResultado) {
		return switch (novoResultado) {
			case SEM_CONSERTO -> status == StatusOS.EM_DIAGNOSTICO || status == StatusOS.EM_REPARO;
			case RECUSADO -> status == StatusOS.AGUARDANDO_APROVACAO;
			case REPARADO -> status == StatusOS.EM_REPARO;
		};
	}

	/**
	 * Devolve o aparelho. Se foi reparado, a garantia começa na data local da entrega e cobre
	 * {@code garantiaDias} dias depois dela: entregue em 01/03 com 90 dias, vale até 30/05.
	 * Os valores são gravados uma vez e nunca recalculados.
	 */
	void entregar(Instant agora, ZoneId fusoDaLoja, int garantiaDias) {
		mudarPara(StatusOS.ENTREGUE, null);
		entregueEm = agora;
		if (resultado == ResultadoOS.REPARADO) {
			this.garantiaDias = garantiaDias;
			garantiaAte = agora.atZone(fusoDaLoja).toLocalDate().plusDays(garantiaDias);
		}
	}

	/** Só um aparelho entregue como reparado tem garantia. */
	boolean temGarantia() {
		return garantiaAte != null;
	}

	/** Recebe orçamento no diagnóstico, numa revisão durante o reparo ou depois de uma recusa. */
	boolean aceitaOrcamento() {
		return status == StatusOS.EM_DIAGNOSTICO || status == StatusOS.EM_REPARO
				|| (status == StatusOS.AGUARDANDO_RETIRADA && resultado == ResultadoOS.RECUSADO);
	}

	/** Texto vazio apaga o diagnóstico, o que só é aceito antes de a OS depender dele. */
	void registrarDiagnostico(String novoDiagnostico, LocalDate novaPrevisao) {
		if (status.isFinal()) {
			throw new ResponseStatusException(CONFLICT, "A OS está encerrada");
		}
		if (novoDiagnostico == null && status != StatusOS.RECEBIDA && status != StatusOS.EM_DIAGNOSTICO) {
			throw new ResponseStatusException(CONFLICT, "Nesta etapa, a OS precisa de diagnóstico");
		}
		boolean mudou = !Objects.equals(diagnostico, novoDiagnostico)
				|| !Objects.equals(previsaoEntrega, novaPrevisao);
		if (mudou) {
			diagnostico = novoDiagnostico;
			previsaoEntrega = novaPrevisao;
			atualizadoEm = Instant.now();
		}
	}

	public Long getId() {
		return id;
	}

	public Long getEmpresaId() {
		return empresaId;
	}

	public Long getNumero() {
		return numero;
	}

	public Long getEquipamentoId() {
		return equipamentoId;
	}

	public StatusOS getStatus() {
		return status;
	}

	public ResultadoOS getResultado() {
		return resultado;
	}

	public String getDefeitoRelatado() {
		return defeitoRelatado;
	}

	public String getEstadoEntrada() {
		return estadoEntrada;
	}

	public String getAcessorios() {
		return acessorios;
	}

	public String getDiagnostico() {
		return diagnostico;
	}

	public LocalDate getPrevisaoEntrega() {
		return previsaoEntrega;
	}

	public Instant getCriadoEm() {
		return criadoEm;
	}

	public Long getOsGarantiaDeId() {
		return osGarantiaDeId;
	}

	public Integer getGarantiaDias() {
		return garantiaDias;
	}

	public LocalDate getGarantiaAte() {
		return garantiaAte;
	}

	public Instant getEntregueEm() {
		return entregueEm;
	}

	public int getVersao() {
		return versao;
	}

	/** O que foi registrado na chegada do aparelho, já normalizado pela requisição. */
	record EntradaDoAparelho(String defeitoRelatado, String estadoEntrada, String acessorios,
			LocalDate previsaoEntrega) {
	}

}
