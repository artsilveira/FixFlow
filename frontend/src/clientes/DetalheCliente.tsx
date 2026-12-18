import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, mensagemDe } from '../api'
import { TabelaDeOrdens } from '../ordens/Ordens'
import type { OsNaFila } from '../ordens/tipos'
import { Botao, MensagemDeErro } from '../ui'
import { FormularioCliente } from './FormularioCliente'
import { FormularioEquipamento } from './FormularioEquipamento'
import { formatarTelefone, NOME_DO_TIPO, type Cliente, type Equipamento } from './tipos'

type Detalhe = { cliente: Cliente; equipamentos: Equipamento[] }

/** O que está aberto para edição: no máximo um formulário por vez. */
type Edicao = { de: 'cliente' } | { de: 'novo-equipamento' } | { de: 'equipamento'; id: number } | null

export function DetalheCliente() {
  const { id } = useParams()
  const caminho = `/api/clientes/${id}`
  const [detalhe, setDetalhe] = useState<Detalhe | null>(null)
  const [erro, setErro] = useState('')
  const [edicao, setEdicao] = useState<Edicao>(null)
  const [ordens, setOrdens] = useState<OsNaFila[]>([])
  const [erroNasOrdens, setErroNasOrdens] = useState('')

  const recarregar = useCallback(async () => {
    setDetalhe(await api<Detalhe>(caminho))
    setEdicao(null)
  }, [caminho])

  useEffect(() => {
    api<Detalhe>(caminho).then(setDetalhe, (falha) => setErro(mensagemDe(falha)))
    api<OsNaFila[]>(`/api/ordens?clienteId=${id}`).then(setOrdens, (falha) => setErroNasOrdens(mensagemDe(falha)))
  }, [caminho, id])

  if (!detalhe) {
    return (
      <>
        <MensagemDeErro>{erro}</MensagemDeErro>
        {erro && <VoltarParaClientes />}
      </>
    )
  }

  const { cliente, equipamentos } = detalhe

  return (
    <div className="max-w-5xl">
      <VoltarParaClientes />

      {edicao?.de === 'cliente' ? (
        <>
          <h1 className="estreita mb-8 text-4xl">Editar cliente</h1>
          <FormularioCliente
            inicial={cliente}
            rotuloDoBotao="Salvar cliente"
            aoSalvar={async (dados) => {
              await api(caminho, { metodo: 'PUT', corpo: dados })
              await recarregar()
            }}
            aoCancelar={() => setEdicao(null)}
          />
        </>
      ) : (
        <section className="mb-12">
          <div className="mb-4 flex flex-wrap items-end justify-between gap-6">
            <h1 className="estreita text-4xl">{cliente.nome}</h1>
            <Botao variante="texto" onClick={() => setEdicao({ de: 'cliente' })}>
              Editar cliente
            </Botao>
          </div>
          <dl className="grid max-w-2xl gap-x-8 gap-y-3 sm:grid-cols-[auto_1fr]">
            <dt className="text-sm text-mudo">Telefone</dt>
            <dd className="tabular-nums">{formatarTelefone(cliente.telefone)}</dd>
            <dt className="text-sm text-mudo">E-mail</dt>
            <dd>{cliente.email ?? 'Não informado'}</dd>
            {cliente.observacoes && (
              <>
                <dt className="text-sm text-mudo">Observações</dt>
                <dd className="whitespace-pre-line">{cliente.observacoes}</dd>
              </>
            )}
          </dl>
        </section>
      )}

      <section aria-labelledby="titulo-equipamentos">
        <div className="mb-4 flex flex-wrap items-end justify-between gap-6">
          <h2 id="titulo-equipamentos" className="estreita text-2xl">
            Equipamentos
          </h2>
          {edicao?.de !== 'novo-equipamento' && (
            <Botao onClick={() => setEdicao({ de: 'novo-equipamento' })}>Adicionar equipamento</Botao>
          )}
        </div>

        {edicao?.de === 'novo-equipamento' && (
          <FormularioEquipamento
            rotuloDoBotao="Adicionar equipamento"
            aoSalvar={async (dados) => {
              await api(`${caminho}/equipamentos`, { metodo: 'POST', corpo: dados })
              await recarregar()
            }}
            aoCancelar={() => setEdicao(null)}
          />
        )}

        {equipamentos.length === 0 ? (
          <p className="text-mudo">Nenhum equipamento cadastrado para este cliente.</p>
        ) : (
          <ul className="max-w-3xl divide-y divide-linha border border-linha bg-white">
            {equipamentos.map((equipamento) =>
              edicao?.de === 'equipamento' && edicao.id === equipamento.id ? (
                <li key={equipamento.id} className="p-4">
                  <FormularioEquipamento
                    inicial={equipamento}
                    rotuloDoBotao="Salvar equipamento"
                    aoSalvar={async (dados) => {
                      await api(`${caminho}/equipamentos/${equipamento.id}`, { metodo: 'PUT', corpo: dados })
                      await recarregar()
                    }}
                    aoCancelar={() => setEdicao(null)}
                  />
                </li>
              ) : (
                <li key={equipamento.id} className="flex flex-wrap items-center justify-between gap-4 px-4 py-3.5">
                  <div>
                    <p className="font-semibold">
                      {equipamento.marca} {equipamento.modelo}
                    </p>
                    <p className="text-sm text-mudo">
                      {NOME_DO_TIPO[equipamento.tipo]}
                      {equipamento.numeroSerie && `, série ${equipamento.numeroSerie}`}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <Botao variante="texto" onClick={() => setEdicao({ de: 'equipamento', id: equipamento.id })}>
                      Editar
                    </Botao>
                    <Link
                      to={`/ordens/nova?cliente=${cliente.id}&equipamento=${equipamento.id}`}
                      className="rounded bg-etiqueta px-4 py-2 text-sm font-semibold text-grafite hover:bg-[#e3b422]"
                    >
                      Abrir OS
                    </Link>
                  </div>
                </li>
              ),
            )}
          </ul>
        )}
      </section>

      <MensagemDeErro>{erroNasOrdens}</MensagemDeErro>
      {ordens.length > 0 && (
        <section aria-labelledby="titulo-ordens" className="mt-12">
          <h2 id="titulo-ordens" className="estreita mb-4 text-2xl">
            Ordens de serviço
          </h2>
          <TabelaDeOrdens ordens={ordens} />
        </section>
      )}
    </div>
  )
}

function VoltarParaClientes() {
  return (
    <Link to="/clientes" className="mb-6 inline-block text-[15px] font-semibold text-tapete hover:underline">
      Voltar para clientes
    </Link>
  )
}
