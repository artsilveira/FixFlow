import { useState } from 'react'
import { Botao } from '../ui'
import type { OrdemServico } from './tipos'

type Props = {
  os: OrdemServico
  enviando: boolean
  aoGerar: () => Promise<LinkGerado | null>
  aoRevogar: () => void
}

/** O token e a data de criação do link a que ele pertence. */
export type LinkGerado = { token: string; criadoEm: string }

function enderecoDoLink(token: string): string {
  return `${window.location.origin}/acompanhar/${token}`
}

/** O token só existe na resposta da geração: depois disso a loja vê apenas a validade do link. */
export function LinkDoCliente({ os, enviando, aoGerar, aoRevogar }: Props) {
  const [gerado, setGerado] = useState<(LinkGerado & { copia: 'pendente' | 'feita' | 'falhou' }) | null>(null)
  const link = os.linkPublico
  // Se outra pessoa gerou um link depois, o token guardado aqui já não vale.
  const tokenDoLinkAtual = link && gerado?.criadoEm === link.criadoEm ? gerado : null

  if (os.status === 'ENTREGUE' || os.status === 'CANCELADA') {
    return null
  }

  async function gerar() {
    const novo = await aoGerar()
    setGerado(novo && { ...novo, copia: 'pendente' })
  }

  /** Fora de HTTPS o navegador não oferece a área de transferência; aí a cópia fica com o usuário. */
  async function copiar(atual: LinkGerado) {
    try {
      await navigator.clipboard.writeText(enderecoDoLink(atual.token))
      setGerado({ ...atual, copia: 'feita' })
    } catch {
      setGerado({ ...atual, copia: 'falhou' })
    }
  }

  return (
    <section aria-labelledby="titulo-link" className="mb-10 border-[1.5px] border-linha bg-white p-5">
      <h2 id="titulo-link" className="estreita mb-2 text-2xl">
        Link para o cliente
      </h2>

      {tokenDoLinkAtual && (
        <>
          <label htmlFor="link-gerado" className="mb-1.5 block text-[15px] font-semibold">
            Link de acompanhamento
          </label>
          <input
            id="link-gerado"
            readOnly
            value={enderecoDoLink(tokenDoLinkAtual.token)}
            onFocus={(evento) => evento.target.select()}
            className="mb-3 w-full rounded border-[1.5px] border-linha bg-papel px-3 py-2.5 text-sm"
          />
          <p className="mb-4 text-sm text-mudo">
            Copie e envie ao cliente agora. Por segurança, o link não fica guardado e não aparece de novo.
          </p>
          <Botao onClick={() => void copiar(tokenDoLinkAtual)}>
            {tokenDoLinkAtual.copia === 'feita' ? 'Link copiado' : 'Copiar link'}
          </Botao>
          {tokenDoLinkAtual.copia === 'falhou' && (
            <p role="alert" className="mt-3 text-sm text-alerta">
              Não foi possível copiar automaticamente. Selecione o link acima e copie.
            </p>
          )}
        </>
      )}

      {link && !tokenDoLinkAtual && (
        <>
          <p className="mb-4">
            Link ativo até <strong>{new Date(link.expiraEm).toLocaleDateString('pt-BR')}</strong>. Se o cliente perdeu o
            link, gere um novo: o anterior deixa de funcionar.
          </p>
          <div className="flex flex-wrap gap-3">
            <Botao variante="escuro" disabled={enviando} onClick={() => void gerar()}>
              Gerar novo link
            </Botao>
            <Botao variante="texto" disabled={enviando} onClick={aoRevogar}>
              Revogar link
            </Botao>
          </div>
        </>
      )}

      {!link && (
        <>
          <p className="mb-4 text-mudo">
            O cliente acompanha a OS pelo celular, sem login. O link vale 30 dias e para de funcionar na entrega.
          </p>
          <Botao variante="escuro" disabled={enviando} onClick={() => void gerar()}>
            Gerar link
          </Botao>
        </>
      )}
    </section>
  )
}
