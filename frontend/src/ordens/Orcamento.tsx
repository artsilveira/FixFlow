import { useState, type FormEvent } from 'react'
import { AreaDeTexto, Botao, CLASSE_DO_CONTROLE } from '../ui'
import {
  formatarDataHora,
  formatarDinheiro,
  NOME_DO_CANAL,
  type CanalDecisao,
  type ItemOrcamento,
  type Orcamento,
  type OrdemServico,
} from './tipos'

/** Envia uma ação da OS; resolve true quando a API aceitou. */
export type Executar = (sufixo: string, corpo: Record<string, unknown>, metodo?: 'POST' | 'PUT') => Promise<boolean>

type Props = { os: OrdemServico; enviando: boolean; executar: Executar }

/** Recebe orçamento no diagnóstico, numa revisão durante o reparo ou depois de uma recusa. */
function aceitaOrcamento(os: OrdemServico) {
  return (
    os.status === 'EM_DIAGNOSTICO' ||
    os.status === 'EM_REPARO' ||
    (os.status === 'AGUARDANDO_RETIRADA' && os.resultado === 'RECUSADO')
  )
}

export function SecaoOrcamento({ os, enviando, executar }: Props) {
  const [editando, setEditando] = useState(false)
  const rascunho = os.orcamentos.find((orcamento) => orcamento.status === 'RASCUNHO')
  const podeOrcar = aceitaOrcamento(os)

  if (os.orcamentos.length === 0 && !podeOrcar) {
    return null
  }

  async function salvar(itens: ItemOrcamento[], observacao: string) {
    if (await executar('orcamento/rascunho', { itens, observacao }, 'PUT')) {
      setEditando(false)
    }
  }

  return (
    <section aria-labelledby="titulo-orcamento" className="mb-10">
      <h2 id="titulo-orcamento" className="estreita mb-4 text-2xl">
        Orçamento
      </h2>

      {editando ? (
        <EditorDeOrcamento
          inicial={rascunho ?? os.orcamentos[0]}
          enviando={enviando}
          aoSalvar={(itens, observacao) => void salvar(itens, observacao)}
          aoCancelar={() => setEditando(false)}
        />
      ) : (
        podeOrcar && (
          <div className="mb-5">
            <Botao variante={rascunho ? 'texto' : 'primario'} onClick={() => setEditando(true)}>
              {rotuloDoBotao(os, rascunho)}
            </Botao>
          </div>
        )
      )}

      {os.orcamentos.map((orcamento) =>
        orcamento.substituidoEm ? (
          <details key={orcamento.id} className="mb-3 border border-linha bg-white px-5 py-3 text-mudo">
            <summary className="cursor-pointer">
              Versão {orcamento.numeroVersao}, {orcamento.status === 'APROVADO' ? 'aprovada' : 'recusada'} e substituída
              em {formatarDataHora(orcamento.substituidoEm)}
            </summary>
            <div className="mt-3">
              <TabelaDeItens orcamento={orcamento} />
            </div>
          </details>
        ) : (
          <article
            key={orcamento.id}
            aria-label={`Versão ${orcamento.numeroVersao}`}
            className={`mb-4 bg-white p-5 ${orcamento.status === 'RASCUNHO' ? 'border-[1.5px] border-dashed border-linha' : 'border border-linha'} ${orcamento.status === 'ENVIADO' ? 'border-l-4 border-l-etiqueta' : ''}`}
          >
            <p className="font-semibold">Versão {orcamento.numeroVersao}</p>
            <p className="mb-4 text-sm text-mudo">{situacao(orcamento, os)}</p>
            <TabelaDeItens orcamento={orcamento} />
            {orcamento.observacao && <p className="mt-3 whitespace-pre-line">{orcamento.observacao}</p>}
            {orcamento.status === 'RASCUNHO' && !editando && podeOrcar && (
              <Envio
                revisao={os.status !== 'EM_DIAGNOSTICO'}
                enviando={enviando}
                aoEnviar={(observacao) => void executar('orcamento/enviar', { observacao })}
              />
            )}
            {orcamento.status === 'ENVIADO' && os.status === 'AGUARDANDO_APROVACAO' && (
              <Decisao
                enviando={enviando}
                aoDecidir={(decisao, canal, motivo) =>
                  void executar(`orcamento/${orcamento.id}/${decisao}`, {
                    canal,
                    motivo,
                  })
                }
              />
            )}
          </article>
        ),
      )}
    </section>
  )
}

function rotuloDoBotao(os: OrdemServico, rascunho: Orcamento | undefined): string {
  if (rascunho) {
    return 'Editar rascunho'
  }
  return os.orcamentos.length > 0 ? 'Fazer nova versão' : 'Fazer orçamento'
}

function situacao(orcamento: Orcamento, os: OrdemServico): string {
  const canal = orcamento.canalDecisao ? ` ${NOME_DO_CANAL[orcamento.canalDecisao]}` : ''
  switch (orcamento.status) {
    case 'RASCUNHO':
      return 'Rascunho, ainda não enviado ao cliente.'
    case 'ENVIADO': {
      const espera = os.status === 'AGUARDANDO_APROVACAO' ? 'esperando a resposta do cliente' : 'sem resposta'
      return `Enviado em ${formatarDataHora(orcamento.enviadoEm!)}, ${espera}.`
    }
    case 'APROVADO':
      return `Aprovado${canal} em ${formatarDataHora(orcamento.decididoEm!)}.`
    case 'RECUSADO':
      return `Recusado${canal} em ${formatarDataHora(orcamento.decididoEm!)}.${orcamento.motivoRecusa ? ` Motivo: ${orcamento.motivoRecusa}` : ''}`
  }
}

function TabelaDeItens({ orcamento }: { orcamento: Orcamento }) {
  return (
    <table className="w-full border-collapse text-[15px]">
      <thead>
        <tr className="border-b-[1.5px] border-grafite text-left text-sm text-mudo">
          <th className="py-2 pr-3 font-semibold">Item</th>
          <th className="px-3 py-2 text-right font-semibold">Qtd.</th>
          <th className="px-3 py-2 text-right font-semibold">Valor</th>
          <th className="py-2 pl-3 text-right font-semibold">Subtotal</th>
        </tr>
      </thead>
      <tbody>
        {orcamento.itens.map((item, indice) => (
          <tr key={indice} className="border-b border-linha">
            <td className="py-2 pr-3">
              {item.descricao}
              <span className="block text-sm text-mudo">{item.tipo === 'PECA' ? 'Peça' : 'Serviço'}</span>
            </td>
            <td className="px-3 py-2 text-right tabular-nums">{item.quantidade}</td>
            <td className="px-3 py-2 text-right whitespace-nowrap tabular-nums">
              {formatarDinheiro(item.valorUnitario)}
            </td>
            <td className="py-2 pl-3 text-right whitespace-nowrap tabular-nums">
              {formatarDinheiro(item.valorUnitario * item.quantidade)}
            </td>
          </tr>
        ))}
      </tbody>
      <tfoot>
        <tr>
          <td colSpan={3} className="pt-3 text-right font-semibold">
            Total
          </td>
          <td className="estreita pt-3 pl-3 text-right text-xl whitespace-nowrap tabular-nums">
            {formatarDinheiro(orcamento.total)}
          </td>
        </tr>
      </tfoot>
    </table>
  )
}

type Linha = {
  chave: number
  tipo: ItemOrcamento['tipo']
  descricao: string
  quantidade: string
  valor: string
}

let proximaChave = 0

function linhaDe(item?: ItemOrcamento): Linha {
  return {
    chave: proximaChave++,
    tipo: item?.tipo ?? 'SERVICO',
    descricao: item?.descricao ?? '',
    quantidade: String(item?.quantidade ?? 1),
    valor: item ? item.valorUnitario.toFixed(2) : '',
  }
}

type PropsEditor = {
  inicial?: Orcamento
  enviando: boolean
  aoSalvar: (itens: ItemOrcamento[], observacao: string) => void
  aoCancelar: () => void
}

/** Abre com os itens do rascunho ou, numa nova versão, com os da versão anterior. */
function EditorDeOrcamento({ inicial, enviando, aoSalvar, aoCancelar }: PropsEditor) {
  const [linhas, setLinhas] = useState<Linha[]>(() =>
    inicial && inicial.itens.length > 0 ? inicial.itens.map(linhaDe) : [linhaDe()],
  )
  const total = linhas.reduce((soma, linha) => soma + Number(linha.quantidade) * Number(linha.valor || 0), 0)

  function alterar(chave: number, campo: keyof Omit<Linha, 'chave'>, valor: string) {
    setLinhas((atuais) => atuais.map((linha) => (linha.chave === chave ? { ...linha, [campo]: valor } : linha)))
  }

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    aoSalvar(
      linhas.map((linha) => ({
        tipo: linha.tipo,
        descricao: linha.descricao,
        quantidade: Number(linha.quantidade),
        valorUnitario: Number(linha.valor),
      })),
      String(new FormData(evento.currentTarget).get('observacaoOrcamento')),
    )
  }

  return (
    <form onSubmit={aoEnviar} aria-label="Editar orçamento" className="mb-6 border border-linha bg-white p-5">
      {linhas.map((linha, indice) => (
        <fieldset key={linha.chave} className="mb-4 grid gap-3 border-b border-linha pb-4 sm:grid-cols-[8rem_1fr]">
          <legend className="sr-only">Item {indice + 1}</legend>
          <label className="text-sm font-semibold">
            Tipo
            <select
              value={linha.tipo}
              onChange={(evento) => alterar(linha.chave, 'tipo', evento.target.value)}
              className={`mt-1 ${CLASSE_DO_CONTROLE}`}
            >
              <option value="SERVICO">Serviço</option>
              <option value="PECA">Peça</option>
            </select>
          </label>
          <label className="text-sm font-semibold">
            Descrição
            <input
              value={linha.descricao}
              onChange={(evento) => alterar(linha.chave, 'descricao', evento.target.value)}
              maxLength={300}
              required
              className={`mt-1 ${CLASSE_DO_CONTROLE}`}
            />
          </label>
          <div className="flex items-end gap-3 sm:col-span-2">
            <label className="w-24 text-sm font-semibold">
              Qtd.
              <input
                type="number"
                min={1}
                max={9999}
                value={linha.quantidade}
                onChange={(evento) => alterar(linha.chave, 'quantidade', evento.target.value)}
                required
                className={`mt-1 ${CLASSE_DO_CONTROLE}`}
              />
            </label>
            <label className="w-36 text-sm font-semibold">
              Valor (R$)
              <input
                type="number"
                min={0}
                step={0.01}
                value={linha.valor}
                onChange={(evento) => alterar(linha.chave, 'valor', evento.target.value)}
                required
                className={`mt-1 ${CLASSE_DO_CONTROLE}`}
              />
            </label>
            <Botao
              variante="texto"
              disabled={linhas.length === 1}
              aria-label={`Remover item ${indice + 1}`}
              onClick={() => setLinhas((atuais) => atuais.filter((atual) => atual.chave !== linha.chave))}
            >
              Remover
            </Botao>
          </div>
        </fieldset>
      ))}
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <Botao variante="texto" onClick={() => setLinhas((atuais) => [...atuais, linhaDe()])}>
          Adicionar item
        </Botao>
        <p className="tabular-nums">
          Total <span className="estreita ml-2 text-2xl">{formatarDinheiro(total)}</span>
        </p>
      </div>
      <AreaDeTexto
        rotulo="Observação para o cliente (opcional)"
        id="observacaoOrcamento"
        maxLength={2000}
        rows={2}
        defaultValue={inicial?.status === 'RASCUNHO' ? (inicial.observacao ?? '') : ''}
      />
      <div className="flex gap-3">
        <Botao variante="escuro" type="submit" disabled={enviando}>
          Salvar rascunho
        </Botao>
        <Botao variante="texto" onClick={aoCancelar}>
          Cancelar
        </Botao>
      </div>
    </form>
  )
}

type PropsEnvio = {
  revisao: boolean
  enviando: boolean
  aoEnviar: (observacao: string) => void
}

/** Numa revisão, o motivo é obrigatório e fica no histórico da OS. */
function Envio({ revisao, enviando, aoEnviar }: PropsEnvio) {
  function aoSubmeter(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    aoEnviar(String(new FormData(evento.currentTarget).get('observacaoEnvio')))
  }

  return (
    <form onSubmit={aoSubmeter} aria-label="Enviar orçamento" className="mt-5 border-t border-linha pt-5">
      <AreaDeTexto
        rotulo={revisao ? 'Motivo da nova versão' : 'Observação no histórico (opcional)'}
        id="observacaoEnvio"
        maxLength={2000}
        rows={2}
        required={revisao}
      />
      <Botao type="submit" disabled={enviando}>
        Enviar ao cliente
      </Botao>
      <p className="mt-2 text-sm text-mudo">Depois de enviado, o orçamento não pode mais ser alterado.</p>
    </form>
  )
}

type PropsDecisao = {
  enviando: boolean
  aoDecidir: (decisao: 'aprovar' | 'recusar', canal: CanalDecisao, motivo: string) => void
}

function Decisao({ enviando, aoDecidir }: PropsDecisao) {
  const [canal, setCanal] = useState<CanalDecisao>('BALCAO')
  const [motivo, setMotivo] = useState('')

  return (
    <div role="group" aria-label="Resposta do cliente" className="mt-5 border-t border-linha pt-5">
      <p className="mb-3 font-semibold">Resposta do cliente</p>
      <label className="mb-4 block max-w-xs text-sm font-semibold">
        Como o cliente respondeu
        <select
          value={canal}
          onChange={(evento) => setCanal(evento.target.value as CanalDecisao)}
          className={`mt-1 ${CLASSE_DO_CONTROLE}`}
        >
          <option value="BALCAO">No balcão</option>
          <option value="TELEFONE">Por telefone</option>
          <option value="MENSAGEM">Por mensagem</option>
        </select>
      </label>
      <label className="mb-4 block text-sm font-semibold">
        Motivo da recusa (opcional)
        <input
          value={motivo}
          onChange={(evento) => setMotivo(evento.target.value)}
          maxLength={2000}
          className={`mt-1 ${CLASSE_DO_CONTROLE}`}
        />
      </label>
      <div className="flex flex-wrap gap-3">
        <Botao disabled={enviando} onClick={() => aoDecidir('aprovar', canal, '')}>
          Cliente aprovou
        </Botao>
        <Botao variante="escuro" disabled={enviando} onClick={() => aoDecidir('recusar', canal, motivo)}>
          Cliente recusou
        </Botao>
      </div>
    </div>
  )
}
