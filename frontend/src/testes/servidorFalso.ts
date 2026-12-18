import { vi } from 'vitest'

type Resposta = { status?: number; corpo?: unknown }
type Rotas = Record<string, Resposta | ((corpo: unknown) => Resposta)>

/**
 * Substitui o fetch por respostas fixas, indexadas por "MÉTODO caminho".
 * Devolve o mock para conferir o que foi enviado.
 */
export function servidorFalso(rotas: Rotas) {
  const fetch = vi.fn(async (caminho: string, init: RequestInit = {}) => {
    const chave = `${init.method ?? 'GET'} ${caminho}`
    const rota = rotas[chave]
    if (rota === undefined) {
      throw new Error(`Chamada inesperada: ${chave}`)
    }
    const { status = 200, corpo } = typeof rota === 'function' ? rota(JSON.parse(String(init.body ?? 'null'))) : rota
    return new Response(corpo === undefined ? null : JSON.stringify(corpo), {
      status,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}

export const SEM_SESSAO = { status: 401, corpo: { detail: 'Full authentication is required.' } }
