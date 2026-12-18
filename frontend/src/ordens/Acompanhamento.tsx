import { useEffect, useState } from 'react'
import { useParams } from 'react-router'
import { api, ErroApi, mensagemDe } from '../api'
import { EtiquetaDaOS } from './EtiquetaDaOS'
import {
  descreverStatus,
  formatarData,
  formatarDinheiro,
  numeroDaOS,
  type ItemOrcamento,
  type ResultadoOS,
  type StatusOrcamento,
  type StatusOS,
} from './tipos'

type Pagina = {
  loja: string
  numero: number
  marca: string
  modelo: string
  status: StatusOS
  resultado: ResultadoOS | null
  previsaoEntrega: string | null
  orcamento: {
    numeroVersao: number
    status: Exclude<StatusOrcamento, 'RASCUNHO'>
    observacao: string | null
    itens: ItemOrcamento[]
    total: number
  } | null
}

const LINK_INVALIDO =
  'Este link não funciona mais. Ele pode ter vencido ou sido trocado por outro. Peça um novo à loja.'

/** Explica a situação do aparelho para quem não conhece os nomes internos das etapas. */
function situacao({ status, resultado }: Pagina): string {
  switch (status) {
    case 'RECEBIDA':
      return 'Recebemos o seu aparelho. Ele está na fila para o diagnóstico.'
    case 'EM_DIAGNOSTICO':
      return 'O técnico está avaliando o aparelho para preparar o orçamento.'
    case 'AGUARDANDO_APROVACAO':
      return 'O orçamento está pronto e aguarda a sua decisão. Para aprovar ou recusar, fale com a loja.'
    case 'EM_REPARO':
      return 'O orçamento foi aprovado e o aparelho está em reparo.'
    case 'AGUARDANDO_RETIRADA':
      if (resultado === 'REPARADO') {
        return 'O aparelho está pronto. Já pode ser retirado na loja.'
      }
      if (resultado === 'RECUSADO') {
        return 'O orçamento foi recusado. O aparelho já pode ser retirado na loja.'
      }
      return 'Não foi possível consertar o aparelho. Ele já pode ser retirado na loja.'
    case 'ENTREGUE':
      return 'O aparelho já foi entregue.'
    case 'CANCELADA':
      return 'Esta ordem de serviço foi cancelada.'
  }
}

const SITUACAO_DO_ORCAMENTO: Record<Exclude<StatusOrcamento, 'RASCUNHO'>, string> = {
  ENVIADO: 'Aguardando a sua decisão',
  APROVADO: 'Aprovado',
  RECUSADO: 'Recusado',
}

/** Página aberta pelo cliente, sem login, a partir do link que a loja enviou. */
export function Acompanhamento() {
  const { token } = useParams()
  const [pagina, setPagina] = useState<Pagina | null>(null)
  const [erro, setErro] = useState('')

  useEffect(() => {
    api<Pagina>(`/api/publico/os/${encodeURIComponent(token ?? '')}`).then(setPagina, (falha) =>
      setErro(falha instanceof ErroApi && falha.status === 404 ? LINK_INVALIDO : mensagemDe(falha)),
    )
  }, [token])

  return (
    <main className="min-h-screen bg-papel px-5 py-10 text-grafite">
      <div className="mx-auto max-w-lg">
        {erro && <p className="text-lg">{erro}</p>}
        {pagina && <Conteudo pagina={pagina} />}
      </div>
    </main>
  )
}

function Conteudo({ pagina }: { pagina: Pagina }) {
  const { orcamento } = pagina
  const mostraPrevisao = pagina.previsaoEntrega && ['RECEBIDA', 'EM_DIAGNOSTICO', 'EM_REPARO'].includes(pagina.status)

  return (
    <>
      <p className="mb-8 text-mudo">
        <span className="font-semibold text-grafite">{pagina.loja}</span>, acompanhamento do seu aparelho
      </p>
      <div className="mb-10 pl-2">
        <EtiquetaDaOS
          numero={numeroDaOS(pagina.numero)}
          aparelho={`${pagina.marca} ${pagina.modelo}`}
          status={descreverStatus(pagina.status, pagina.resultado)}
        />
      </div>

      <h1 className="estreita mb-2 text-3xl">{situacao(pagina)}</h1>
      {mostraPrevisao && <p className="text-mudo">Previsão de entrega: {formatarData(pagina.previsaoEntrega!)}</p>}

      {orcamento && (
        <section aria-labelledby="titulo-orcamento" className="mt-10 border-[1.5px] border-linha bg-white p-5">
          <h2 id="titulo-orcamento" className="estreita text-2xl">
            Orçamento
          </h2>
          <p className="mb-4 text-sm text-mudo">
            Versão {orcamento.numeroVersao}, {SITUACAO_DO_ORCAMENTO[orcamento.status].toLowerCase()}
          </p>
          <table className="w-full border-collapse">
            <tbody>
              {orcamento.itens.map((item, indice) => (
                <tr key={indice} className="border-b border-linha">
                  <td className="py-2 pr-3">
                    {item.quantidade > 1 && `${item.quantidade} × `}
                    {item.descricao}
                  </td>
                  <td className="py-2 text-right tabular-nums">
                    {formatarDinheiro(item.valorUnitario * item.quantidade)}
                  </td>
                </tr>
              ))}
              <tr>
                <td className="pt-3 font-semibold">Total</td>
                <td className="pt-3 text-right text-lg font-semibold tabular-nums">
                  {formatarDinheiro(orcamento.total)}
                </td>
              </tr>
            </tbody>
          </table>
          {orcamento.observacao && <p className="mt-4 whitespace-pre-line text-mudo">{orcamento.observacao}</p>}
        </section>
      )}
    </>
  )
}
