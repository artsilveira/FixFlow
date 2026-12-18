import type { TipoEquipamento } from '../clientes/tipos'

export type StatusOS =
  | 'RECEBIDA'
  | 'EM_DIAGNOSTICO'
  | 'AGUARDANDO_APROVACAO'
  | 'EM_REPARO'
  | 'AGUARDANDO_RETIRADA'
  | 'ENTREGUE'
  | 'CANCELADA'

export type ResultadoOS = 'REPARADO' | 'RECUSADO' | 'SEM_CONSERTO'

export type OsNaFila = {
  id: number
  numero: number
  status: StatusOS
  resultado: ResultadoOS | null
  marca: string
  modelo: string
  clienteNome: string
  criadoEm: string
  previsaoEntrega: string | null
}

export type ItemHistorico = {
  statusAnterior: StatusOS | null
  statusNovo: StatusOS
  observacao: string | null
  usuarioNome: string | null
  criadoEm: string
}

export type StatusOrcamento = 'RASCUNHO' | 'ENVIADO' | 'APROVADO' | 'RECUSADO'

export type CanalDecisao = 'BALCAO' | 'TELEFONE' | 'MENSAGEM' | 'LINK_PUBLICO'

export type ItemOrcamento = {
  tipo: 'SERVICO' | 'PECA'
  descricao: string
  quantidade: number
  valorUnitario: number
}

export type Orcamento = {
  id: number
  numeroVersao: number
  status: StatusOrcamento
  observacao: string | null
  enviadoEm: string | null
  decididoEm: string | null
  canalDecisao: CanalDecisao | null
  motivoRecusa: string | null
  substituidoEm: string | null
  itens: ItemOrcamento[]
  total: number
}

export type OrdemServico = {
  id: number
  numero: number
  status: StatusOS
  resultado: ResultadoOS | null
  defeitoRelatado: string
  estadoEntrada: string
  acessorios: string | null
  diagnostico: string | null
  previsaoEntrega: string | null
  criadoEm: string
  entregueEm: string | null
  garantiaDias: number | null
  garantiaAte: string | null
  versao: number
  retornoEmGarantia: {
    osOriginalId: number
    numeroOriginal: number
    garantiaAte: string
    dentroDoPrazo: boolean
  } | null
  aparelho: {
    equipamentoId: number
    tipo: TipoEquipamento
    marca: string
    modelo: string
    numeroSerie: string | null
    clienteId: number
    clienteNome: string
    clienteTelefone: string
  }
  historico: ItemHistorico[]
  orcamentos: Orcamento[]
  linkPublico: { criadoEm: string; expiraEm: string } | null
}

export const NOME_DO_STATUS: Record<StatusOS, string> = {
  RECEBIDA: 'Recebida',
  EM_DIAGNOSTICO: 'Em diagnóstico',
  AGUARDANDO_APROVACAO: 'Aguardando aprovação',
  EM_REPARO: 'Em reparo',
  AGUARDANDO_RETIRADA: 'Aguardando retirada',
  ENTREGUE: 'Entregue',
  CANCELADA: 'Cancelada',
}

export const NOME_DO_RESULTADO: Record<ResultadoOS, string> = {
  REPARADO: 'reparado',
  RECUSADO: 'orçamento recusado',
  SEM_CONSERTO: 'sem conserto',
}

/** Status com o resultado, quando houver: "Aguardando retirada, sem conserto". */
export function descreverStatus(status: StatusOS, resultado: ResultadoOS | null): string {
  return resultado ? `${NOME_DO_STATUS[status]}, ${NOME_DO_RESULTADO[resultado]}` : NOME_DO_STATUS[status]
}

export const NOME_DO_CANAL: Record<CanalDecisao, string> = {
  BALCAO: 'no balcão',
  TELEFONE: 'por telefone',
  MENSAGEM: 'por mensagem',
  LINK_PUBLICO: 'pelo link',
}

const REAIS = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })

export function formatarDinheiro(valor: number): string {
  return REAIS.format(valor)
}

/** O número como aparece na etiqueta: 7 vira 0007. */
export function numeroDaOS(numero: number): string {
  return String(numero).padStart(4, '0')
}

/** "2026-12-20" vira 20/12/2026, sem passar por fuso horário. */
export function formatarData(data: string): string {
  const [ano, mes, dia] = data.split('-')
  return `${dia}/${mes}/${ano}`
}

/** A data de hoje no computador do usuário, no formato da API. */
export function hoje(): string {
  return new Date().toLocaleDateString('sv')
}

export function formatarDataHora(instante: string): string {
  return new Date(instante).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
}
