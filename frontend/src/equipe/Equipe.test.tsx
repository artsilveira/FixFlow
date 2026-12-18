import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ProvedorSessao } from '../sessao'
import { servidorFalso } from '../testes/servidorFalso'
import { Equipe } from './Equipe'

const ANA = { id: 1, nome: 'Ana Ribeiro', email: 'ana@central.com', papel: 'DONO', ativo: true, deveTrocarSenha: false }
const BRUNO = { id: 2, nome: 'Bruno Lima', email: 'bruno@central.com', papel: 'FUNCIONARIO', ativo: true, deveTrocarSenha: false }

function abrir() {
  document.cookie = 'XSRF-TOKEN=t'
  render(
    <MemoryRouter>
      <ProvedorSessao>
        <Equipe />
      </ProvedorSessao>
    </MemoryRouter>,
  )
}

const linhaDe = async (nome: string) => (await screen.findByText(nome)).closest('tr')!

describe('equipe', () => {
  it('não oferece ações sobre o próprio usuário', async () => {
    servidorFalso({ 'GET /api/auth/eu': { corpo: ANA }, 'GET /api/usuarios': { corpo: [ANA, BRUNO] } })

    abrir()

    const propria = await linhaDe('Ana Ribeiro')
    expect(within(propria).queryByRole('button')).not.toBeInTheDocument()
    expect(within(await linhaDe('Bruno Lima')).getByRole('button', { name: 'Desativar' })).toBeInTheDocument()
  })

  it('mostra a senha provisória uma vez, depois de adicionar', async () => {
    const carla = { id: 3, nome: 'Carla Souza', email: 'carla@central.com', papel: 'FUNCIONARIO', ativo: true, deveTrocarSenha: true }
    let equipe = [ANA, BRUNO]
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: ANA },
      'GET /api/usuarios': () => ({ corpo: equipe }),
      'POST /api/usuarios': () => {
        equipe = [...equipe, carla]
        return { status: 201, corpo: { usuario: carla, senhaProvisoria: 'Kp7mWq3xRt9a' } }
      },
    })
    abrir()

    await userEvent.click(await screen.findByRole('button', { name: 'Adicionar pessoa' }))
    await userEvent.type(screen.getByLabelText('Nome'), 'Carla Souza')
    await userEvent.type(screen.getByLabelText('E-mail'), 'carla@central.com')
    await userEvent.click(screen.getByRole('button', { name: 'Adicionar' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Kp7mWq3xRt9a')
    expect(within(await linhaDe('Carla Souza')).getByText('Aguardando primeiro acesso')).toBeInTheDocument()
    const envio = fetch.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(JSON.parse(String(envio[1]!.body))).toEqual({ nome: 'Carla Souza', email: 'carla@central.com', papel: 'FUNCIONARIO' })
  })

  it('mostra a recusa do backend ao rebaixar o último dono', async () => {
    const outroDono = { ...BRUNO, papel: 'DONO' }
    servidorFalso({
      'GET /api/auth/eu': { corpo: ANA },
      'GET /api/usuarios': { corpo: [ANA, outroDono] },
      'PUT /api/usuarios/2/papel': { status: 409, corpo: { detail: 'A empresa precisa de pelo menos um dono ativo' } },
    })
    abrir()

    await userEvent.click(within(await linhaDe('Bruno Lima')).getByRole('button', { name: 'Tornar funcionário' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A empresa precisa de pelo menos um dono ativo')
  })

  it('só desativa depois da confirmação', async () => {
    const fetch = servidorFalso({ 'GET /api/auth/eu': { corpo: ANA }, 'GET /api/usuarios': { corpo: [ANA, BRUNO] } })
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    abrir()

    await userEvent.click(within(await linhaDe('Bruno Lima')).getByRole('button', { name: 'Desativar' }))

    expect(window.confirm).toHaveBeenCalled()
    expect(fetch.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)
  })
})
