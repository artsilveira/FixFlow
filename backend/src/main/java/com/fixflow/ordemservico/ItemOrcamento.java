package com.fixflow.ordemservico;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Uma linha do orçamento, como a tela envia e como a resposta devolve. */
record ItemOrcamento(
		@NotNull TipoItemOrcamento tipo,
		@NotBlank @Size(max = 300) String descricao,
		@NotNull @Min(1) @Max(9999) Integer quantidade,
		@NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal valorUnitario) {

	/** Valores com menos de duas casas ganham as duas, como o banco devolve: 150 e 150.00 são iguais. */
	ItemOrcamento {
		descricao = descricao == null ? null : descricao.strip();
		if (valorUnitario != null && valorUnitario.scale() < 2) {
			valorUnitario = valorUnitario.setScale(2);
		}
	}

	BigDecimal subtotal() {
		return valorUnitario.multiply(BigDecimal.valueOf(quantidade));
	}

}
