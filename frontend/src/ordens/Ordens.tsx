import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api, mensagemDe } from '../api'
import { MensagemDeErro } from '../ui'
import { descreverStatus, formatarData, hoje, NOME_DO_STATUS, numeroDaOS, type OsNaFila, type StatusOS } from './tipos'

const ESPERA_DA_BUSCA_MS = 300

const ETAPAS_ATE_FICAR_PRONTO: StatusOS[] = ['RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO', 'EM_REPARO']

const ETAPAS_ABERTAS: StatusOS[] = [...ETAPAS_ATE_FICAR_PRONTO, 'AGUARDANDO_RETIRADA']

/** Previsão vencida de um aparelho que ainda não ficou pronto. */
function atrasada(os: OsNaFila): boolean {
  return (
    os.previsaoEntrega !== null &&
    os.previsaoEntrega < hoje() &&
    ETAPAS_ATE_FICAR_PRONTO.includes(os.status)
  )
}

export function Ordens() {
  const [fila, setFila] = useState<OsNaFila[] | null>(null)
  const [etapa, setEtapa] = useState<StatusOS | null>(null)
  const [termo, setTermo] = useState('')
  const [busca, setBusca] = useState<{ termo: string; ordens: OsNaFila[] } | null>(null)
  const [erro, setErro] = useState('')
  const termoLimpo = termo.trim()

  useEffect(() => {
    api<OsNaFila[]>('/api/ordens').then(setFila, (falha) => setErro(mensagemDe(falha)))
  }, [])

  useEffect(() => {
    if (!termoLimpo) {
      return
    }
    let atual = true
    const espera = setTimeout(() => {
      api<OsNaFila[]>(`/api/ordens?busca=${encodeURIComponent(termoLimpo)}`).then(
        (ordens) => {
          if (atual) {
            setErro('')
            setBusca({ termo: termoLimpo, ordens })
          }
        },
        (falha) => atual && setErro(mensagemDe(falha)),
      )
    }, ESPERA_DA_BUSCA_MS)
    return () => {
      atual = false
      clearTimeout(espera)
    }
  }, [termoLimpo])

  const resultadoDaBusca = termoLimpo && busca?.termo === termoLimpo ? busca.ordens : null
  const naEtapa = fila && (etapa ? fila.filter((os) => os.status === etapa) : fila)

  return (
    <div className="max-w-5xl">
      <div className="mb-7 flex flex-wrap items-end justify-between gap-6">
        <div>
          <h1 className="estreita text-4xl">Ordens de serviço</h1>
          <p className="mt-1.5 text-mudo">Aparelhos na assistência, do mais recente ao mais antigo.</p>
        </div>
        <Link to="/clientes" className="rounded bg-etiqueta px-5 py-3 font-semibold text-grafite hover:bg-[#e3b422]">
          Abrir OS
        </Link>
      </div>

      <div className="mb-6 max-w-xl">
        <label htmlFor="busca-os" className="mb-1.5 block text-[15px] font-semibold">
          Buscar OS
        </label>
        <input
          id="busca-os"
          type="search"
          value={termo}
          onChange={(evento) => setTermo(evento.target.value)}
          aria-describedby="busca-os-dica"
          className="w-full rounded border-[1.5px] border-linha bg-white px-3.5 py-3 focus:border-grafite"
        />
        <p id="busca-os-dica" className="mt-1 text-sm text-mudo">
          Número da OS, nome ou telefone do cliente, aparelho ou número de série. Inclui as já entregues.
        </p>
      </div>

      <MensagemDeErro>{erro}</MensagemDeErro>

      {termoLimpo
        ? resultadoDaBusca && <ResultadoDaBusca termo={termoLimpo} ordens={resultadoDaBusca} />
        : fila && (
            <>
              <div role="group" aria-label="Filtrar por etapa" className="mb-5 flex flex-wrap gap-2">
                <BotaoDeEtapa ativo={etapa === null} quantidade={fila.length} aoEscolher={() => setEtapa(null)}>
                  Todas
                </BotaoDeEtapa>
                {ETAPAS_ABERTAS.map((status) => (
                  <BotaoDeEtapa
                    key={status}
                    ativo={etapa === status}
                    quantidade={fila.filter((os) => os.status === status).length}
                    aoEscolher={() => setEtapa(status)}
                  >
                    {NOME_DO_STATUS[status]}
                  </BotaoDeEtapa>
                ))}
              </div>
              {naEtapa && naEtapa.length > 0 ? (
                <TabelaDeOrdens ordens={naEtapa} />
              ) : (
                <p className="text-mudo">
                  {etapa
                    ? 'Nenhuma OS nesta etapa.'
                    : 'Nenhuma OS em andamento. Para abrir uma, escolha o cliente e depois o aparelho.'}
                </p>
              )}
            </>
          )}
    </div>
  )
}

function ResultadoDaBusca({ termo, ordens }: { termo: string; ordens: OsNaFila[] }) {
  if (ordens.length === 0) {
    return <p className="text-mudo">Nenhuma OS encontrada para "{termo}".</p>
  }
  return <TabelaDeOrdens ordens={ordens} />
}

type PropsEtapa = { ativo: boolean; quantidade: number; aoEscolher: () => void; children: string }

function BotaoDeEtapa({ ativo, quantidade, aoEscolher, children }: PropsEtapa) {
  return (
    <button
      type="button"
      aria-pressed={ativo}
      onClick={aoEscolher}
      className={`cursor-pointer rounded border-[1.5px] px-3 py-1.5 text-sm font-semibold ${ativo ? 'border-grafite bg-grafite text-white' : 'border-linha bg-white hover:border-grafite'}`}
    >
      {children} <span className="tabular-nums opacity-70">{quantidade}</span>
    </button>
  )
}

export function TabelaDeOrdens({ ordens }: { ordens: OsNaFila[] }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full border-collapse border border-linha bg-white">
        <thead>
          <tr className="border-b-[1.5px] border-grafite text-left text-sm text-mudo">
            <th className="px-4 py-3 font-semibold">OS</th>
            <th className="px-4 py-3 font-semibold">Aparelho e cliente</th>
            <th className="px-4 py-3 font-semibold">Situação</th>
            <th className="px-4 py-3 font-semibold">Previsão</th>
          </tr>
        </thead>
        <tbody>
          {ordens.map((os) => (
            <tr key={os.id} className="border-b border-linha">
              <td className="px-4 py-3.5">
                <Link
                  to={`/ordens/${os.id}`}
                  className="estreita inline-block bg-etiqueta px-2 py-0.5 text-xl tabular-nums hover:bg-[#e3b422]"
                >
                  {numeroDaOS(os.numero)}
                </Link>
              </td>
              <td className="px-4 py-3.5">
                <span className="block font-semibold">
                  {os.marca} {os.modelo}
                </span>
                <span className="text-sm text-mudo">{os.clienteNome}</span>
              </td>
              <td className="px-4 py-3.5 text-sm">{descreverStatus(os.status, os.resultado)}</td>
              <td className="px-4 py-3.5 text-sm whitespace-nowrap tabular-nums">
                {os.previsaoEntrega && formatarData(os.previsaoEntrega)}
                {atrasada(os) && <span className="block font-semibold text-alerta">Atrasada</span>}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
