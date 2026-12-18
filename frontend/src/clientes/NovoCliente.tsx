import { useNavigate } from 'react-router'
import { api } from '../api'
import { FormularioCliente } from './FormularioCliente'
import type { Cliente } from './tipos'

export function NovoCliente() {
  const navegar = useNavigate()

  return (
    <div>
      <h1 className="estreita mb-8 text-4xl">Cadastrar cliente</h1>
      <FormularioCliente
        rotuloDoBotao="Cadastrar cliente"
        aoSalvar={async (dados) => {
          const cliente = await api<Cliente>('/api/clientes', { metodo: 'POST', corpo: dados })
          navegar(`/clientes/${cliente.id}`, { replace: true })
        }}
        aoCancelar={() => navegar('/clientes')}
      />
    </div>
  )
}
