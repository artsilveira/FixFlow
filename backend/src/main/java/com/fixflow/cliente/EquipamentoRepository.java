package com.fixflow.cliente;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface EquipamentoRepository extends JpaRepository<Equipamento, Long> {

	List<Equipamento> findByClienteIdOrderByIdAsc(Long clienteId);

	Optional<Equipamento> findByIdAndClienteIdAndEmpresaId(Long id, Long clienteId, Long empresaId);

}
