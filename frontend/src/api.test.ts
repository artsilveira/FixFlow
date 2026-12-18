import { describe, expect, it } from 'vitest'
import { api, ErroApi } from './api'
import { servidorFalso } from './testes/servidorFalso'

describe('api', () => {
  it('envia o token do cookie XSRF-TOKEN nas requisições que alteram dados', async () => {
    document.cookie = 'XSRF-TOKEN=abc%3D'
    const fetch = servidorFalso({ 'POST /api/auth/logout': { status: 204 } })

    await api('/api/auth/logout', { metodo: 'POST' })

    expect(fetch.mock.calls[0][1]?.headers).toMatchObject({ 'X-XSRF-TOKEN': 'abc=' })
  })

  it('busca o token antes, quando o cookie ainda não existe', async () => {
    const fetch = servidorFalso({
      'GET /api/auth/csrf': { corpo: {} },
      'POST /api/auth/logout': { status: 204 },
    })
    fetch.mockImplementationOnce(async () => {
      document.cookie = 'XSRF-TOKEN=novo'
      return new Response('{}')
    })

    await api('/api/auth/logout', { metodo: 'POST' })

    expect(fetch.mock.calls.map(([caminho]) => caminho)).toEqual(['/api/auth/csrf', '/api/auth/logout'])
    expect(fetch.mock.calls[1][1]?.headers).toMatchObject({ 'X-XSRF-TOKEN': 'novo' })
  })

  it('usa a mensagem escrita pelo backend', async () => {
    servidorFalso({ 'GET /api/x': { status: 409, corpo: { detail: 'E-mail já cadastrado' } } })

    await expect(api('/api/x')).rejects.toEqual(new ErroApi(409, 'E-mail já cadastrado'))
  })

  it('troca a mensagem genérica do framework por uma em português', async () => {
    servidorFalso({ 'GET /api/x': { status: 400, corpo: { detail: 'Invalid request content.' } } })

    await expect(api('/api/x')).rejects.toThrow('Confira os dados informados.')
  })
})
