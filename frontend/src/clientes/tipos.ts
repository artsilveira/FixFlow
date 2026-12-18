export type Cliente = {
  id: number
  nome: string
  telefone: string
  email: string | null
  observacoes: string | null
}

export type TipoEquipamento = 'CELULAR' | 'TABLET' | 'NOTEBOOK' | 'CONSOLE' | 'OUTRO'

export type Equipamento = {
  id: number
  tipo: TipoEquipamento
  marca: string
  modelo: string
  numeroSerie: string | null
}

export const NOME_DO_TIPO: Record<TipoEquipamento, string> = {
  CELULAR: 'Celular',
  TABLET: 'Tablet',
  NOTEBOOK: 'Notebook',
  CONSOLE: 'Console',
  OUTRO: 'Outro',
}

export function somenteDigitos(texto: string): string {
  return texto.replace(/\D/g, '')
}

/**
 * 11988887777 vira (11) 98888-7777. Com 12 ou 13 dígitos, os dois primeiros são o código
 * do país: 5511988887777 vira +55 (11) 98888-7777.
 */
export function formatarTelefone(telefone: string): string {
  const comPais = telefone.length > 11
  const pais = comPais ? `+${telefone.slice(0, 2)} ` : ''
  const nacional = comPais ? telefone.slice(2) : telefone
  const ddd = nacional.slice(0, 2)
  const numero = nacional.slice(2)
  const corte = numero.length - 4
  return `${pais}(${ddd}) ${numero.slice(0, corte)}-${numero.slice(corte)}`
}
