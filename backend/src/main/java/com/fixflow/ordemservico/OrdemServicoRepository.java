package com.fixflow.ordemservico;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

interface OrdemServicoRepository extends JpaRepository<OrdemServico, Long> {

	Optional<OrdemServico> findByIdAndEmpresaId(Long id, Long empresaId);

	/** Primeiro passo de toda alteração da OS (ADR 0004): serializa as operações da mesma OS. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from OrdemServico o where o.id = :id and o.empresaId = :empresaId")
	Optional<OrdemServico> travar(@Param("id") Long id, @Param("empresaId") Long empresaId);

	@Query("""
			select new com.fixflow.ordemservico.AparelhoDaOS(e.id, e.tipo, e.marca, e.modelo, e.numeroSerie,
				c.id, c.nome, c.telefone)
			from Equipamento e join Cliente c on c.id = e.clienteId
			where e.id = :equipamentoId and e.empresaId = :empresaId""")
	Optional<AparelhoDaOS> buscarAparelho(@Param("equipamentoId") Long equipamentoId,
			@Param("empresaId") Long empresaId);

	@Query("""
			select new com.fixflow.ordemservico.OsNaFila(o.id, o.numero, o.status, o.resultado, e.marca, e.modelo,
				c.nome, o.criadoEm, o.previsaoEntrega)
			from OrdemServico o
				join Equipamento e on e.id = o.equipamentoId
				join Cliente c on c.id = e.clienteId
			where o.empresaId = :empresaId
				and o.status not in (com.fixflow.ordemservico.StatusOS.ENTREGUE,
					com.fixflow.ordemservico.StatusOS.CANCELADA)
			order by o.numero desc""")
	List<OsNaFila> listarAbertas(@Param("empresaId") Long empresaId, Limit limite);

	@Query("""
			select new com.fixflow.ordemservico.OsNaFila(o.id, o.numero, o.status, o.resultado, e.marca, e.modelo,
				c.nome, o.criadoEm, o.previsaoEntrega)
			from OrdemServico o
				join Equipamento e on e.id = o.equipamentoId
				join Cliente c on c.id = e.clienteId
			where o.empresaId = :empresaId and c.id = :clienteId
			order by o.numero desc""")
	List<OsNaFila> listarDoCliente(@Param("empresaId") Long empresaId, @Param("clienteId") Long clienteId,
			Limit limite);

	/**
	 * Busca em todas as OS da empresa, inclusive as encerradas. {@code padrao} já vem com os curingas
	 * escapados; {@code numero} e {@code telefone} recebem valores que nunca casam quando não se aplicam.
	 */
	@Query("""
			select new com.fixflow.ordemservico.OsNaFila(o.id, o.numero, o.status, o.resultado, e.marca, e.modelo,
				c.nome, o.criadoEm, o.previsaoEntrega)
			from OrdemServico o
				join Equipamento e on e.id = o.equipamentoId
				join Cliente c on c.id = e.clienteId
			where o.empresaId = :empresaId and (
				o.numero = :numero
				or c.telefone like :telefone
				or cast(function('sem_acento', c.nome) as String)
					like cast(function('sem_acento', :padrao) as String) escape '\\'
				or cast(function('sem_acento', concat(e.marca, ' ', e.modelo)) as String)
					like cast(function('sem_acento', :padrao) as String) escape '\\'
				or lower(e.numeroSerie) like lower(:padrao) escape '\\')
			order by o.numero desc""")
	List<OsNaFila> buscar(@Param("empresaId") Long empresaId, @Param("numero") long numero,
			@Param("telefone") String telefone, @Param("padrao") String padrao, Limit limite);

	@Query("""
			select new com.fixflow.ordemservico.ItemHistorico(h.statusAnterior, h.statusNovo, h.observacao,
				u.nome, h.criadoEm)
			from HistoricoOS h left join Usuario u on u.id = h.usuarioId
			where h.ordemServicoId = :ordemServicoId
			order by h.id""")
	List<ItemHistorico> listarHistorico(@Param("ordemServicoId") Long ordemServicoId);

}
