import type { FormEvent } from 'react'
import { Botao, CLASSE_DO_CONTROLE, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'
import { formatarTelefone, somenteDigitos, type Cliente } from './tipos'

export type DadosCliente = Omit<Cliente, 'id'>

type Props = {
  inicial?: Cliente
  rotuloDoBotao: string
  aoSalvar: (dados: DadosCliente) => Promise<void>
  aoCancelar: () => void
}

export function FormularioCliente({ inicial, rotuloDoBotao, aoSalvar, aoCancelar }: Props) {
  const { enviando, erro, setErro, enviar } = useEnvio()

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    const telefone = somenteDigitos(String(dados.get('telefone')))
    if (telefone.length < 10 || telefone.length > 13) {
      setErro('Informe o telefone com DDD, por exemplo (11) 98888-7777.')
      return
    }
    void enviar(() =>
      aoSalvar({
        nome: String(dados.get('nome')),
        telefone,
        email: String(dados.get('email')) || null,
        observacoes: String(dados.get('observacoes')) || null,
      }),
    )
  }

  return (
    <form onSubmit={aoEnviar} className="max-w-xl">
      <MensagemDeErro>{erro}</MensagemDeErro>
      <Campo rotulo="Nome" id="nome" maxLength={120} defaultValue={inicial?.nome} required autoFocus />
      <Campo
        rotulo="Telefone"
        id="telefone"
        type="tel"
        maxLength={25}
        defaultValue={inicial && formatarTelefone(inicial.telefone)}
        dica="Com DDD. Pode digitar com ou sem pontuação."
        required
      />
      <Campo rotulo="E-mail (opcional)" id="email" type="email" maxLength={254} defaultValue={inicial?.email ?? ''} />
      <div className="mb-6">
        <label htmlFor="observacoes" className="mb-1.5 block text-[15px] font-semibold">
          Observações (opcional)
        </label>
        <textarea
          id="observacoes"
          name="observacoes"
          rows={3}
          maxLength={2000}
          defaultValue={inicial?.observacoes ?? ''}
          className={CLASSE_DO_CONTROLE}
        />
      </div>
      <div className="flex gap-3">
        <Botao type="submit" disabled={enviando}>
          {rotuloDoBotao}
        </Botao>
        <Botao variante="texto" onClick={aoCancelar}>
          Cancelar
        </Botao>
      </div>
    </form>
  )
}
