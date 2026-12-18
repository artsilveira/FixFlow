import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { Rotas } from './Aplicacao'
import { ProvedorSessao } from './sessao'
import { SEM_SESSAO, servidorFalso } from './testes/servidorFalso'

const DONO = { id: 1, nome: 'Ana Ribeiro', email: 'ana@central.com', papel: 'DONO', deveTrocarSenha: false }
const FUNCIONARIO = { id: 2, nome: 'Bruno Lima', email: 'bruno@central.com', papel: 'FUNCIONARIO', deveTrocarSenha: false }

function abrir(caminho: string) {
  document.cookie = 'XSRF-TOKEN=t'
  render(
    <MemoryRouter initialEntries={[caminho]}>
      <ProvedorSessao>
        <Rotas />
      </ProvedorSessao>
    </MemoryRouter>,
  )
}

describe('rotas', () => {
  it('sem sessão, manda para a tela de entrada', async () => {
    servidorFalso({ 'GET /api/auth/eu': SEM_SESSAO })

    abrir('/equipe')

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })

  it('depois de entrar, cai na lista de clientes', async () => {
    servidorFalso({
      'GET /api/auth/eu': SEM_SESSAO,
      'POST /api/auth/login': { corpo: DONO },
      'GET /api/clientes?busca=': { corpo: [] },
    })
    abrir('/entrar')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@central.com')
    await userEvent.type(screen.getByLabelText('Senha'), 'senha-secreta')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('heading', { name: 'Clientes' })).toBeInTheDocument()
  })

  it('mostra o erro de login devolvido pelo backend', async () => {
    servidorFalso({
      'GET /api/auth/eu': SEM_SESSAO,
      'POST /api/auth/login': { status: 401, corpo: { detail: 'E-mail ou senha inválidos' } },
    })
    abrir('/entrar')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@central.com')
    await userEvent.type(screen.getByLabelText('Senha'), 'errada')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha inválidos')
  })

  it('com senha provisória, só a troca de senha fica acessível', async () => {
    servidorFalso({ 'GET /api/auth/eu': { corpo: { ...FUNCIONARIO, deveTrocarSenha: true } } })

    abrir('/equipe')

    expect(await screen.findByRole('heading', { name: 'Escolha sua senha' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Trocar senha' })).not.toBeInTheDocument()
  })

  it('a troca de senha confere a confirmação antes de enviar', async () => {
    const fetch = servidorFalso({ 'GET /api/auth/eu': { corpo: { ...FUNCIONARIO, deveTrocarSenha: true } } })
    abrir('/senha')

    await userEvent.type(await screen.findByLabelText('Senha provisória'), 'Kp7mWq3xRt9a')
    await userEvent.type(screen.getByLabelText('Nova senha'), 'minha-senha-1')
    await userEvent.type(screen.getByLabelText('Confirme a nova senha'), 'minha-senha-2')
    await userEvent.click(screen.getByRole('button', { name: 'Salvar senha' }))

    expect(screen.getByRole('alert')).toHaveTextContent('A confirmação não é igual à nova senha.')
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('o funcionário não vê a equipe no menu', async () => {
    servidorFalso({ 'GET /api/auth/eu': { corpo: FUNCIONARIO }, 'GET /api/clientes?busca=': { corpo: [] } })

    abrir('/')

    expect(await screen.findByRole('link', { name: 'Clientes' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Equipe' })).not.toBeInTheDocument()
  })
})
