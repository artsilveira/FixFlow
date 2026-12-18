package com.fixflow.ordemservico;

import java.time.LocalDate;

/**
 * A OS original de um retorno em garantia. Fora do prazo o sistema só avisa: a loja decide se
 * atende como garantia.
 */
record RetornoEmGarantia(Long osOriginalId, Long numeroOriginal, LocalDate garantiaAte, boolean dentroDoPrazo) {
}
