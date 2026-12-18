import { useEffect, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { api, mensagemDe } from '../api'
import { formatarTelefone } from '../clientes/tipos'
import { useSessao } from '../sessao'
import { AreaDeTexto, Botao, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'
import { EtiquetaDaOS } from './EtiquetaDaOS'
import { LinkDoCliente, type LinkGerado } from './LinkDoCliente'
import { SecaoOrcamento, type Executar } from './Orcamento'
import {
  descreverStatus,
  formatarData,
  formatarDataHora,
  NOME_DO_STATUS,
  numeroDaOS,
  type OrdemServico,
  type StatusOS,
} from './tipos'

const CANCELAVEIS: StatusOS[] = ['RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO', 'EM_REPARO']
const COM_DIAGNOSTICO_EDITAVEL: StatusOS[] = [...CANCELAVEIS, 'AGUARDANDO_RETIRADA']

export function DetalheOS() {
  const { id } = useParams()
  const caminho = `/api/ordens/${id}`
  const { usuario } = useSessao()
  const [os, setOs] = useState<OrdemServico | null>(null)
  const [erroAoCarregar, setErroAoCarregar] = useState('')
  const [confirmando, setConfirmando] = useState<'cancelamento' | 'entrega' | null>(null)
  const acao = useEnvio()

  useEffect(() => {
    api<OrdemServico>(caminho).then(setOs, (falha) => setErroAoCarregar(mensagemDe(falha)))
  }, [caminho])

  if (!os) {
    return <MensagemDeErro>{erroAoCarregar}</MensagemDeErro>
  }

  /** Envia a versão que a tela mostra; a resposta já traz a OS atualizada. */
  const executar: Executar = async (sufixo, corpo, metodo = 'POST') => {
    let aceita = false
    await acao.enviar(async () => {
      setOs(await api<OrdemServico>(`${caminho}/${sufixo}`, { metodo, corpo: { ...corpo, versao: os!.versao } }))
      setConfirmando(null)
      aceita = true
    })
    return aceita
  }

  /** A resposta traz o token, que só aparece aqui, e a OS com a versão nova. */
  async function gerarLink(): Promise<LinkGerado | null> {
    let novo: LinkGerado | null = null
    await acao.enviar(async () => {
      const gerado = await api<{ token: string; os: OrdemServico }>(`${caminho}/link`, {
        metodo: 'POST',
        corpo: { versao: os!.versao },
      })
      setOs(gerado.os)
      novo = { token: gerado.token, criadoEm: gerado.os.linkPublico!.criadoEm }
    })
    return novo
  }

  function recarregar() {
    void acao.enviar(async () => setOs(await api<OrdemServico>(caminho)))
  }

  const { aparelho } = os
  const descricaoDoAparelho = `${aparelho.marca} ${aparelho.modelo}`
  const podeCancelar = usuario?.papel === 'DONO' && CANCELAVEIS.includes(os.status)

  return (
    <div className="max-w-5xl">
      <div className="mb-10 flex flex-wrap items-center gap-x-12 gap-y-6">
        <EtiquetaDaOS
          numero={numeroDaOS(os.numero)}
          aparelho={descricaoDoAparelho}
          status={descreverStatus(os.status, os.resultado)}
        />
        <div>
          <h1 className="estreita text-4xl">OS {numeroDaOS(os.numero)}</h1>
          <p className="mt-1.5">
            <Link to={`/clientes/${aparelho.clienteId}`} className="font-semibold text-tapete hover:underline">
              {aparelho.clienteNome}
            </Link>
            <span className="text-mudo">, {formatarTelefone(aparelho.clienteTelefone)}</span>
          </p>
          <p className="text-sm text-mudo">
            Recebida em {formatarDataHora(os.criadoEm)}
            {os.entregueEm
              ? `. Entregue em ${formatarDataHora(os.entregueEm)}`
              : os.previsaoEntrega && `. Previsão de entrega: ${formatarData(os.previsaoEntrega)}`}
          </p>
          {os.garantiaAte && (
            <p className="mt-1 font-semibold">
              Garantia até {formatarData(os.garantiaAte)} ({os.garantiaDias} dias)
            </p>
          )}
          <Link
            to={`/ordens/${os.id}/comprovante`}
            className="mt-2 inline-block text-[15px] font-semibold text-tapete hover:underline"
          >
            Imprimir comprovante
          </Link>
        </div>
      </div>

      {os.retornoEmGarantia && <RetornoEmGarantia retorno={os.retornoEmGarantia} />}

      {acao.erro && (
        <div className="mb-6">
          <MensagemDeErro>{acao.erro}</MensagemDeErro>
          <Botao variante="escuro" onClick={recarregar}>
            Recarregar a OS
          </Botao>
        </div>
      )}

      <div className="grid gap-10 lg:grid-cols-[3fr_2fr]">
        <div>
          <section aria-labelledby="titulo-entrada" className="mb-10">
            <h2 id="titulo-entrada" className="estreita mb-1 text-2xl">
              Entrada do aparelho
            </h2>
            <p className="mb-4 text-sm text-mudo">Registrado na abertura. Não pode ser alterado.</p>
            <dl className="grid gap-x-8 gap-y-3 border-l-4 border-linha pl-5 sm:grid-cols-[auto_1fr]">
              <dt className="text-sm text-mudo">Aparelho</dt>
              <dd>
                {descricaoDoAparelho}
                {aparelho.numeroSerie && <span className="text-mudo">, série {aparelho.numeroSerie}</span>}
              </dd>
              <dt className="text-sm text-mudo">Defeito relatado</dt>
              <dd className="whitespace-pre-line">{os.defeitoRelatado}</dd>
              <dt className="text-sm text-mudo">Estado na entrada</dt>
              <dd className="whitespace-pre-line">{os.estadoEntrada}</dd>
              <dt className="text-sm text-mudo">Acessórios</dt>
              <dd>{os.acessorios ?? 'Nenhum'}</dd>
            </dl>
          </section>

          <Diagnostico
            os={os}
            editavel={COM_DIAGNOSTICO_EDITAVEL.includes(os.status)}
            enviando={acao.enviando}
            aoSalvar={(corpo) => void executar('diagnostico', corpo, 'PUT')}
          />

          <SecaoOrcamento os={os} enviando={acao.enviando} executar={executar} />

          <section aria-label="Ações" className="flex flex-wrap gap-3">
            {os.status === 'RECEBIDA' && (
              <Botao disabled={acao.enviando} onClick={() => void executar('iniciar-diagnostico', {})}>
                Iniciar diagnóstico
              </Botao>
            )}
            {os.status === 'EM_REPARO' && (
              <Botao disabled={acao.enviando} onClick={() => void executar('concluir-reparo', {})}>
                Concluir reparo
              </Botao>
            )}
            {(os.status === 'EM_DIAGNOSTICO' || os.status === 'EM_REPARO') && (
              <Botao
                variante="escuro"
                disabled={acao.enviando || !os.diagnostico}
                title={os.diagnostico ? undefined : 'Registre o diagnóstico antes'}
                onClick={() => void executar('concluir-sem-conserto', {})}
              >
                Concluir sem conserto
              </Botao>
            )}
            {os.status === 'AGUARDANDO_RETIRADA' && !confirmando && (
              <Botao onClick={() => setConfirmando('entrega')}>Entregar ao cliente</Botao>
            )}
            {os.garantiaAte && (
              <Link
                to={`/ordens/nova?cliente=${aparelho.clienteId}&equipamento=${aparelho.equipamentoId}&garantiaDe=${os.id}`}
                className="rounded bg-grafite px-5 py-3 font-semibold text-white hover:bg-black"
              >
                Abrir OS de garantia
              </Link>
            )}
            {podeCancelar && !confirmando && (
              <Botao variante="texto" onClick={() => setConfirmando('cancelamento')}>
                Cancelar OS
              </Botao>
            )}
          </section>

          {confirmando === 'cancelamento' && (
            <Cancelamento
              enviando={acao.enviando}
              aoConfirmar={(motivo) => void executar('cancelar', { motivo })}
              aoDesistir={() => setConfirmando(null)}
            />
          )}
          {confirmando === 'entrega' && (
            <Entrega
              reparado={os.resultado === 'REPARADO'}
              enviando={acao.enviando}
              aoConfirmar={(observacao) => void executar('entregar', { observacao })}
              aoDesistir={() => setConfirmando(null)}
            />
          )}
        </div>

        <div>
          <LinkDoCliente
            os={os}
            enviando={acao.enviando}
            aoGerar={gerarLink}
            aoRevogar={() => void executar('link/revogar', {})}
          />
          <Historico os={os} />
        </div>
      </div>
    </div>
  )
}

type PropsDiagnostico = {
  os: OrdemServico
  editavel: boolean
  enviando: boolean
  aoSalvar: (corpo: { diagnostico: string; previsaoEntrega: string | null }) => void
}

function Diagnostico({ os, editavel, enviando, aoSalvar }: PropsDiagnostico) {
  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    aoSalvar({
      diagnostico: String(dados.get('diagnostico')),
      previsaoEntrega: String(dados.get('previsaoEntrega')) || null,
    })
  }

  return (
    <section aria-labelledby="titulo-diagnostico" className={editavel ? 'mb-8' : 'mb-10'}>
      <h2 id="titulo-diagnostico" className="estreita mb-3 text-2xl">
        Diagnóstico
      </h2>
      {editavel ? (
        // key: o formulário volta aos valores salvos sempre que a OS muda de versão.
        <form key={os.versao} onSubmit={aoEnviar} className="max-w-xl">
          <AreaDeTexto
            rotulo="O que o técnico encontrou"
            id="diagnostico"
            maxLength={4000}
            rows={4}
            defaultValue={os.diagnostico ?? ''}
          />
          <Campo
            rotulo="Previsão de entrega"
            id="previsaoEntrega"
            type="date"
            defaultValue={os.previsaoEntrega ?? ''}
          />
          <Botao variante="escuro" type="submit" disabled={enviando}>
            Salvar diagnóstico
          </Botao>
        </form>
      ) : (
        <p className="whitespace-pre-line">{os.diagnostico ?? 'Sem diagnóstico registrado.'}</p>
      )}
    </section>
  )
}

type PropsCancelamento = {
  enviando: boolean
  aoConfirmar: (motivo: string) => void
  aoDesistir: () => void
}

function Cancelamento({ enviando, aoConfirmar, aoDesistir }: PropsCancelamento) {
  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    aoConfirmar(String(new FormData(evento.currentTarget).get('motivo')))
  }

  return (
    <form onSubmit={aoEnviar} aria-label="Cancelar OS" className="mt-6 max-w-xl border-l-4 border-alerta bg-white p-6">
      <p className="mb-4">Cancelar encerra a OS de vez. Nenhuma ação poderá ser feita nela depois.</p>
      <AreaDeTexto rotulo="Motivo do cancelamento" id="motivo" maxLength={2000} rows={2} required autoFocus />
      <div className="flex gap-3">
        <Botao variante="escuro" type="submit" disabled={enviando}>
          Cancelar OS
        </Botao>
        <Botao variante="texto" onClick={aoDesistir}>
          Voltar
        </Botao>
      </div>
    </form>
  )
}

type PropsEntrega = {
  reparado: boolean
  enviando: boolean
  aoConfirmar: (observacao: string) => void
  aoDesistir: () => void
}

function Entrega({ reparado, enviando, aoConfirmar, aoDesistir }: PropsEntrega) {
  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    aoConfirmar(String(new FormData(evento.currentTarget).get('observacaoEntrega')))
  }

  return (
    <form
      onSubmit={aoEnviar}
      aria-label="Entregar ao cliente"
      className="mt-6 max-w-xl border-l-4 border-tapete bg-white p-6"
    >
      <p className="mb-4">
        A entrega encerra a OS.
        {reparado && ' A garantia começa a contar hoje.'}
      </p>
      <AreaDeTexto rotulo="Observação (opcional)" id="observacaoEntrega" maxLength={2000} rows={2} />
      <div className="flex gap-3">
        <Botao type="submit" disabled={enviando}>
          Confirmar entrega
        </Botao>
        <Botao variante="texto" onClick={aoDesistir}>
          Voltar
        </Botao>
      </div>
    </form>
  )
}

function RetornoEmGarantia({ retorno }: { retorno: NonNullable<OrdemServico['retornoEmGarantia']> }) {
  return (
    <p
      className={`mb-8 max-w-3xl border-l-4 bg-white px-4 py-3 ${retorno.dentroDoPrazo ? 'border-tapete' : 'border-alerta'}`}
    >
      Retorno em garantia da{' '}
      <Link to={`/ordens/${retorno.osOriginalId}`} className="font-semibold text-tapete hover:underline">
        OS {numeroDaOS(retorno.numeroOriginal)}
      </Link>
      {retorno.dentroDoPrazo
        ? `, dentro do prazo (garantia até ${formatarData(retorno.garantiaAte)}).`
        : `, fora do prazo: a garantia terminou em ${formatarData(retorno.garantiaAte)}.`}
    </p>
  )
}

function Historico({ os }: { os: OrdemServico }) {
  return (
    <section aria-labelledby="titulo-historico">
      <h2 id="titulo-historico" className="estreita mb-4 text-2xl">
        Histórico
      </h2>
      <ol className="border-l-2 border-linha">
        {os.historico.map((item, indice) => (
          <li key={indice} className="relative mb-5 pl-5">
            <span aria-hidden="true" className="absolute top-1.5 -left-[7px] size-3 rounded-full bg-tapete" />
            <p className="font-semibold">{NOME_DO_STATUS[item.statusNovo]}</p>
            <p className="text-sm text-mudo">
              {formatarDataHora(item.criadoEm)}
              {item.usuarioNome && `, por ${item.usuarioNome}`}
            </p>
            {item.observacao && <p className="mt-1 whitespace-pre-line">{item.observacao}</p>}
          </li>
        ))}
      </ol>
    </section>
  )
}
