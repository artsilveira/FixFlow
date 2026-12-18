import { useEffect, useState, type ReactNode } from 'react'
import { Link, useParams } from 'react-router'
import { api, mensagemDe } from '../api'
import { formatarTelefone, NOME_DO_TIPO } from '../clientes/tipos'
import { MensagemDeErro } from '../ui'
import {
  descreverStatus,
  formatarData,
  formatarDataHora,
  formatarDinheiro,
  NOME_DO_RESULTADO,
  numeroDaOS,
  type OrdemServico,
} from './tipos'

type Dados = { loja: { nome: string }; os: OrdemServico }

/** Folha A4 para imprimir e o cliente assinar: entrada do aparelho, orçamento aprovado e entrega. */
export function ComprovanteOS() {
  const { id } = useParams()
  const [dados, setDados] = useState<Dados | null>(null)
  const [erro, setErro] = useState('')

  useEffect(() => {
    Promise.all([api<{ nome: string }>('/api/empresa'), api<OrdemServico>(`/api/ordens/${id}`)]).then(
      ([loja, os]) => setDados({ loja, os }),
      (falha) => setErro(mensagemDe(falha)),
    )
  }, [id])

  if (!dados) {
    return <MensagemDeErro>{erro}</MensagemDeErro>
  }

  const { loja, os } = dados
  const { aparelho } = os
  const aprovado = os.orcamentos.find((orcamento) => orcamento.status === 'APROVADO' && !orcamento.substituidoEm)

  return (
    <div className="min-h-screen bg-papel py-10 print:bg-white print:py-0">
      <div className="mx-auto mb-6 flex max-w-[210mm] justify-between px-4 print:hidden">
        <Link to={`/ordens/${os.id}`} className="font-semibold text-tapete hover:underline">
          Voltar para a OS
        </Link>
        <button
          type="button"
          onClick={() => window.print()}
          className="cursor-pointer rounded bg-grafite px-5 py-3 font-semibold text-white hover:bg-black"
        >
          Imprimir
        </button>
      </div>

      <article className="mx-auto max-w-[210mm] bg-white p-[15mm] text-[14px] leading-snug text-grafite shadow-sm print:p-0 print:shadow-none">
        <header className="mb-6 flex items-start justify-between gap-6 border-b-2 border-grafite pb-4">
          <div>
            <p className="estreita text-2xl">{loja.nome}</p>
            <p className="text-mudo">Comprovante de ordem de serviço</p>
          </div>
          <div className="text-right">
            <p className="estreita text-5xl leading-none tabular-nums">{numeroDaOS(os.numero)}</p>
            <p className="mt-1">{descreverStatus(os.status, os.resultado)}</p>
          </div>
        </header>

        <div className="mb-6 grid grid-cols-2 gap-6">
          <Bloco titulo="Cliente">
            <p className="font-semibold">{aparelho.clienteNome}</p>
            <p>{formatarTelefone(aparelho.clienteTelefone)}</p>
          </Bloco>
          <Bloco titulo="Aparelho">
            <p className="font-semibold">
              {NOME_DO_TIPO[aparelho.tipo]} {aparelho.marca} {aparelho.modelo}
            </p>
            {aparelho.numeroSerie && <p>Série {aparelho.numeroSerie}</p>}
          </Bloco>
        </div>

        <Bloco titulo={`Entrada em ${formatarDataHora(os.criadoEm)}`}>
          <dl className="grid grid-cols-[10rem_1fr] gap-x-4 gap-y-1.5">
            <dt className="text-mudo">Defeito relatado</dt>
            <dd className="whitespace-pre-line">{os.defeitoRelatado}</dd>
            <dt className="text-mudo">Estado na entrada</dt>
            <dd className="whitespace-pre-line">{os.estadoEntrada}</dd>
            <dt className="text-mudo">Acessórios</dt>
            <dd>{os.acessorios ?? 'Nenhum'}</dd>
            {os.previsaoEntrega && !os.entregueEm && (
              <>
                <dt className="text-mudo">Previsão de entrega</dt>
                <dd>{formatarData(os.previsaoEntrega)}</dd>
              </>
            )}
          </dl>
        </Bloco>

        {aprovado && (
          <Bloco titulo={`Orçamento aprovado, versão ${aprovado.numeroVersao}`}>
            <table className="w-full border-collapse">
              <tbody>
                {aprovado.itens.map((item, indice) => (
                  <tr key={indice} className="border-b border-linha">
                    <td className="py-1">
                      {item.quantidade > 1 && `${item.quantidade} × `}
                      {item.descricao}
                    </td>
                    <td className="py-1 text-right tabular-nums">
                      {formatarDinheiro(item.valorUnitario * item.quantidade)}
                    </td>
                  </tr>
                ))}
                <tr>
                  <td className="pt-2 text-right font-semibold">Total</td>
                  <td className="pt-2 text-right font-semibold tabular-nums">{formatarDinheiro(aprovado.total)}</td>
                </tr>
              </tbody>
            </table>
          </Bloco>
        )}

        {os.entregueEm && (
          <Bloco titulo={`Entrega em ${formatarDataHora(os.entregueEm)}`}>
            {os.garantiaAte ? (
              <p>
                Garantia de {os.garantiaDias} dias sobre o serviço realizado, válida até{' '}
                <strong>{formatarData(os.garantiaAte)}</strong>.
              </p>
            ) : (
              <p>Aparelho devolvido {os.resultado && NOME_DO_RESULTADO[os.resultado]}, sem garantia.</p>
            )}
          </Bloco>
        )}

        <div className="mt-16 grid grid-cols-2 gap-12">
          <Assinatura>Assinatura do cliente</Assinatura>
          <Assinatura>{loja.nome}</Assinatura>
        </div>
      </article>
    </div>
  )
}

function Bloco({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <section className="mb-6 break-inside-avoid">
      <h2 className="mb-2 border-b border-linha pb-1 text-[13px] font-semibold text-mudo">{titulo}</h2>
      {children}
    </section>
  )
}

function Assinatura({ children }: { children: ReactNode }) {
  return <p className="border-t border-grafite pt-1.5 text-center text-mudo">{children}</p>
}
