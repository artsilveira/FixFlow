import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { api, mensagemDe } from '../api'
import { CLASSE_DO_CONTROLE, MensagemDeErro } from '../ui'
import { formatarTelefone, type Cliente } from './tipos'

/** Espera a pessoa parar de digitar antes de consultar a API. */
const ESPERA_DA_BUSCA_MS = 300

export function Clientes() {
  const [termo, setTermo] = useState('')
  const [resultado, setResultado] = useState<{ termo: string; clientes: Cliente[] } | null>(null)
  const [erro, setErro] = useState('')
  const navegar = useNavigate()

  useEffect(() => {
    let atual = true
    const espera = setTimeout(() => {
      api<Cliente[]>(`/api/clientes?busca=${encodeURIComponent(termo)}`).then(
        (clientes) => {
          if (atual) {
            setErro('')
            setResultado({ termo, clientes })
          }
        },
        (falha) => atual && setErro(mensagemDe(falha)),
      )
    }, ESPERA_DA_BUSCA_MS)
    return () => {
      atual = false
      clearTimeout(espera)
    }
  }, [termo])

  return (
    <div className="max-w-5xl">
      <div className="mb-7 flex flex-wrap items-end justify-between gap-6">
        <div>
          <h1 className="estreita text-4xl">Clientes</h1>
          <p className="mt-1.5 text-mudo">Quem deixa aparelhos na assistência e como falar com cada um.</p>
        </div>
        <Link
          to="/clientes/novo"
          className="rounded bg-etiqueta px-5 py-3 font-semibold text-grafite hover:bg-[#e3b422]"
        >
          Cadastrar cliente
        </Link>
      </div>

      <label htmlFor="busca" className="mb-1.5 block text-[15px] font-semibold">
        Buscar por nome ou telefone
      </label>
      <input
        id="busca"
        type="search"
        value={termo}
        onChange={(evento) => setTermo(evento.target.value)}
        onKeyDown={(evento) => {
          if (evento.key === 'Enter' && resultado?.clientes.length === 1) {
            navegar(`/clientes/${resultado.clientes[0].id}`)
          }
        }}
        placeholder="Maria, 98888-7777..."
        className={`${CLASSE_DO_CONTROLE} mb-6 max-w-md`}
      />

      <MensagemDeErro>{erro}</MensagemDeErro>
      {resultado && <ListaDeClientes {...resultado} />}
    </div>
  )
}

function ListaDeClientes({ termo, clientes }: { termo: string; clientes: Cliente[] }) {
  const busca = termo.trim()
  if (clientes.length === 0) {
    return (
      <p className="text-mudo">
        {busca ? `Nenhum cliente encontrado para "${busca}".` : 'Nenhum cliente cadastrado ainda.'}
      </p>
    )
  }
  return (
    <>
      {!busca &&<p className="mb-3 text-sm text-mudo">Alterados recentemente</p>}
      <div className="overflow-x-auto">
        <table className="w-full border-collapse border border-linha bg-white">
          <thead>
            <tr className="border-b-[1.5px] border-grafite text-left text-sm text-mudo">
              <th className="px-4 py-3 font-semibold">Nome</th>
              <th className="px-4 py-3 font-semibold">Telefone</th>
              <th className="px-4 py-3 font-semibold">E-mail</th>
            </tr>
          </thead>
          <tbody>
            {clientes.map((cliente) => (
              <tr key={cliente.id} className="border-b border-linha">
                <td className="px-4 py-3.5">
                  <Link to={`/clientes/${cliente.id}`} className="font-semibold text-tapete hover:underline">
                    {cliente.nome}
                  </Link>
                </td>
                <td className="px-4 py-3.5 whitespace-nowrap tabular-nums">{formatarTelefone(cliente.telefone)}</td>
                <td className="px-4 py-3.5 text-mudo">{cliente.email}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}
