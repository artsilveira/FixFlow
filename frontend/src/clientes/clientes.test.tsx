import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { servidorFalso } from '../testes/servidorFalso'
import { Clientes } from './Clientes'
import { DetalheCliente } from './DetalheCliente'
import { NovoCliente } from './NovoCliente'

const MARIA = { id: 7, nome: 'Maria Souza', telefone: '11988887777', email: null, observacoes: null }

function abrir(caminho: string) {
  document.cookie = 'XSRF-TOKEN=t'
  render(
    <MemoryRouter initialEntries={[caminho]}>
      <Routes>
        <Route path="/clientes" element={<Clientes />} />
        <Route path="/clientes/novo" element={<NovoCliente />} />
        <Route path="/clientes/:id" element={<DetalheCliente />} />
      </Routes>
    </MemoryRouter>,
  )
}

const corpoEnviado = (fetch: ReturnType<typeof servidorFalso>, metodo: string) =>
  JSON.parse(String(fetch.mock.calls.find(([, init]) => init?.method === metodo)![1]!.body))

describe('clientes', () => {
  it('lista os recentes e busca pelo termo digitado', async () => {
    servidorFalso({
      'GET /api/clientes?busca=': { corpo: [MARIA] },
      'GET /api/clientes?busca=Jo%C3%A3o': { corpo: [] },
    })
    abrir('/clientes')

    expect(await screen.findByRole('link', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(screen.getByText('(11) 98888-7777')).toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('Buscar por nome ou telefone'), 'João')

    expect(await screen.findByText('Nenhum cliente encontrado para "João".')).toBeInTheDocument()
  })

  it('não envia o cadastro com telefone sem DDD', async () => {
    const fetch = servidorFalso({})
    abrir('/clientes/novo')

    await userEvent.type(screen.getByLabelText('Nome'), 'Maria Souza')
    await userEvent.type(screen.getByLabelText('Telefone'), '98888-7777')
    await userEvent.click(screen.getByRole('button', { name: 'Cadastrar cliente' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Informe o telefone com DDD')
    expect(fetch).not.toHaveBeenCalled()
  })

  it('cadastra com o telefone só em dígitos e abre a ficha do cliente', async () => {
    const fetch = servidorFalso({
      'POST /api/clientes': { status: 201, corpo: MARIA },
      'GET /api/clientes/7': { corpo: { cliente: MARIA, equipamentos: [] } },
      'GET /api/ordens?clienteId=7': { corpo: [] },
    })
    abrir('/clientes/novo')

    await userEvent.type(screen.getByLabelText('Nome'), 'Maria Souza')
    await userEvent.type(screen.getByLabelText('Telefone'), '(11) 98888-7777')
    await userEvent.click(screen.getByRole('button', { name: 'Cadastrar cliente' }))

    expect(await screen.findByRole('heading', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(corpoEnviado(fetch, 'POST')).toEqual({
      nome: 'Maria Souza',
      telefone: '11988887777',
      email: null,
      observacoes: null,
    })
  })

  it('adiciona um equipamento na ficha do cliente', async () => {
    const celular = { id: 3, tipo: 'CELULAR', marca: 'Apple', modelo: 'iPhone 12', numeroSerie: null }
    let equipamentos: unknown[] = []
    const fetch = servidorFalso({
      'GET /api/clientes/7': () => ({ corpo: { cliente: MARIA, equipamentos } }),
      'GET /api/ordens?clienteId=7': {
        corpo: [{ id: 10, numero: 2, status: 'ENTREGUE', resultado: 'REPARADO', marca: 'Samsung', modelo: 'Tab A',
          clienteNome: 'Maria Souza', criadoEm: '2026-12-01T13:00:00Z', previsaoEntrega: null }],
      },
      'POST /api/clientes/7/equipamentos': () => {
        equipamentos = [celular]
        return { status: 201, corpo: celular }
      },
    })
    abrir('/clientes/7')

    await userEvent.click(await screen.findByRole('button', { name: 'Adicionar equipamento' }))
    const formulario = screen.getByRole('form', { name: 'Adicionar equipamento' })
    await userEvent.type(within(formulario).getByLabelText('Marca'), 'Apple')
    await userEvent.type(within(formulario).getByLabelText('Modelo'), 'iPhone 12')
    await userEvent.click(within(formulario).getByRole('button', { name: 'Adicionar equipamento' }))

    expect(await screen.findByText('Apple iPhone 12')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '0002' })).toHaveAttribute('href', '/ordens/10')
    expect(screen.getByText('Entregue, reparado')).toBeInTheDocument()
    expect(corpoEnviado(fetch, 'POST')).toEqual({ tipo: 'CELULAR', marca: 'Apple', modelo: 'iPhone 12', numeroSerie: null })
  })

  it('mostra quando o cliente não existe para a empresa', async () => {
    servidorFalso({
      'GET /api/clientes/99': { status: 404, corpo: { detail: 'Cliente não encontrado' } },
      'GET /api/ordens?clienteId=99': { corpo: [] },
    })

    abrir('/clientes/99')

    expect(await screen.findByRole('alert')).toHaveTextContent('Cliente não encontrado')
    expect(screen.getByRole('link', { name: 'Voltar para clientes' })).toBeInTheDocument()
  })
})
