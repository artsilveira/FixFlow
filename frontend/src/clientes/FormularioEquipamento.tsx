import type { FormEvent } from 'react'
import { Botao, CLASSE_DO_CONTROLE, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'
import { NOME_DO_TIPO, type Equipamento, type TipoEquipamento } from './tipos'

export type DadosEquipamento = Omit<Equipamento, 'id'>

type Props = {
  inicial?: Equipamento
  rotuloDoBotao: string
  aoSalvar: (dados: DadosEquipamento) => Promise<void>
  aoCancelar: () => void
}

export function FormularioEquipamento({ inicial, rotuloDoBotao, aoSalvar, aoCancelar }: Props) {
  const { enviando, erro, enviar } = useEnvio()
  // Ids distintos quando há um formulário de edição e um de inclusão na mesma tela.
  const prefixo = inicial ? `equipamento-${inicial.id}` : 'equipamento-novo'

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    void enviar(() =>
      aoSalvar({
        tipo: dados.get('tipo') as TipoEquipamento,
        marca: String(dados.get('marca')),
        modelo: String(dados.get('modelo')),
        numeroSerie: String(dados.get('numeroSerie')) || null,
      }),
    )
  }

  return (
    <form
      onSubmit={aoEnviar}
      aria-label={inicial ? 'Editar equipamento' : 'Adicionar equipamento'}
      className="mb-6 max-w-xl border border-linha bg-white p-6"
    >
      <MensagemDeErro>{erro}</MensagemDeErro>
      <div className="mb-5">
        <label htmlFor={`${prefixo}-tipo`} className="mb-1.5 block text-[15px] font-semibold">
          Tipo
        </label>
        <select
          id={`${prefixo}-tipo`}
          name="tipo"
          defaultValue={inicial?.tipo ?? 'CELULAR'}
          className={CLASSE_DO_CONTROLE}
        >
          {Object.entries(NOME_DO_TIPO).map(([valor, nome]) => (
            <option key={valor} value={valor}>
              {nome}
            </option>
          ))}
        </select>
      </div>
      <div className="grid gap-x-4 sm:grid-cols-2">
        <Campo rotulo="Marca" id={`${prefixo}-marca`} name="marca" maxLength={60} defaultValue={inicial?.marca} required />
        <Campo
          rotulo="Modelo"
          id={`${prefixo}-modelo`}
          name="modelo"
          maxLength={120}
          defaultValue={inicial?.modelo}
          required
        />
      </div>
      <Campo
        rotulo="IMEI ou número de série (opcional)"
        id={`${prefixo}-numeroSerie`}
        name="numeroSerie"
        maxLength={60}
        defaultValue={inicial?.numeroSerie ?? ''}
      />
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
