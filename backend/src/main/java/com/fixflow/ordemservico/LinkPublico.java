package com.fixflow.ordemservico;

import java.time.Instant;

/** O link ativo da OS, como aparece para a loja. O token só é conhecido na geração. */
record LinkPublico(Instant criadoEm, Instant expiraEm) {

	static LinkPublico de(AcessoPublico acesso) {
		return new LinkPublico(acesso.getCriadoEm(), acesso.getExpiraEm());
	}

}
