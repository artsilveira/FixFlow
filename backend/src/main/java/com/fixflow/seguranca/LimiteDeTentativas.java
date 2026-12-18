package com.fixflow.seguranca;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/** Contagem por chave em janelas fixas, em memória: vale para uma instância (ADR 0003). */
class LimiteDeTentativas {

	private static final int CHAVES_ANTES_DE_LIMPAR = 10_000;

	private final int maximo;
	private final Duration janela;
	private final ConcurrentHashMap<String, Contagem> contagens = new ConcurrentHashMap<>();

	LimiteDeTentativas(int maximo, Duration janela) {
		this.maximo = maximo;
		this.janela = janela;
	}

	boolean atingido(String chave) {
		Contagem contagem = contagens.get(chave);
		return contagem != null && !venceu(contagem, Instant.now()) && contagem.total() >= maximo;
	}

	void registrar(String chave) {
		Instant agora = Instant.now();
		if (contagens.size() > CHAVES_ANTES_DE_LIMPAR) {
			contagens.values().removeIf(contagem -> venceu(contagem, agora));
		}
		contagens.merge(chave, new Contagem(agora, 1), (atual, nova) -> venceu(atual, agora)
				? nova
				: new Contagem(atual.inicio(), atual.total() + 1));
	}

	void esquecer(String chave) {
		contagens.remove(chave);
	}

	private boolean venceu(Contagem contagem, Instant agora) {
		return !agora.isBefore(contagem.inicio().plus(janela));
	}

	private record Contagem(Instant inicio, int total) {
	}

}
