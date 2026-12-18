import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api, mensagemDe } from '../api'
import { MensagemDeErro } from '../ui'
import { descreverStatus, formatarData, numeroDaOS, type OsNaFila } from './tipos'

export function Ordens() {
  const [ordens, setOrdens] = useState<OsNaFila[] | null>(null)
  const [erro, setErro] = useState('')

  useEffect(() => {
    api<OsNaFila[]>('/api/ordens').then(setOrdens, (falha) => setErro(mensagemDe(falha)))
  }, [])

  return (
    <div className="max-w-5xl">
      <div className="mb-7 flex flex-wrap items-end justify-between gap-6">
        <div>
          <h1 className="estreita text-4xl">Ordens de serviço</h1>
          <p className="mt-1.5 text-mudo">Aparelhos na assistência, do mais recente ao mais antigo.</p>
        </div>
        <Link
          to="/clientes"
          className="rounded bg-etiqueta px-5 py-3 font-semibold text-grafite hover:bg-[#e3b422]"
        >
          Abrir OS
        </Link>
      </div>

      <MensagemDeErro>{erro}</MensagemDeErro>
      {ordens?.length === 0 && (
        <p className="text-mudo">
          Nenhuma OS em andamento. Para abrir uma, escolha o cliente e depois o aparelho.
        </p>
      )}
      {ordens && ordens.length > 0 && (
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
                    {os.previsaoEntrega ? formatarData(os.previsaoEntrega) : ''}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
