import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { api, ErroApi } from './api'

export type Papel = 'DONO' | 'FUNCIONARIO'

export type Usuario = {
  id: number
  nome: string
  email: string
  papel: Papel
  deveTrocarSenha: boolean
}

type Sessao = {
  usuario: Usuario | null
  carregando: boolean
  entrar: (email: string, senha: string) => Promise<void>
  sair: () => Promise<void>
  recarregar: () => Promise<void>
}

const ContextoSessao = createContext<Sessao | null>(null)

export function ProvedorSessao({ children }: { children: ReactNode }) {
  const [usuario, setUsuario] = useState<Usuario | null>(null)
  const [carregando, setCarregando] = useState(true)

  const recarregar = useCallback(async () => {
    setUsuario(await usuarioDaSessao())
  }, [])

  useEffect(() => {
    usuarioDaSessao()
      .then(setUsuario)
      .catch(() => setUsuario(null))
      .finally(() => setCarregando(false))
  }, [])

  const entrar = useCallback(async (email: string, senha: string) => {
    setUsuario(await api<Usuario>('/api/auth/login', { metodo: 'POST', corpo: { email, senha } }))
  }, [])

  const sair = useCallback(async () => {
    await api('/api/auth/logout', { metodo: 'POST' })
    setUsuario(null)
  }, [])

  return (
    <ContextoSessao.Provider value={{ usuario, carregando, entrar, sair, recarregar }}>
      {children}
    </ContextoSessao.Provider>
  )
}

/** Sem sessão válida (401) não há usuário; qualquer outra falha segue como erro. */
async function usuarioDaSessao(): Promise<Usuario | null> {
  try {
    return await api<Usuario>('/api/auth/eu')
  } catch (erro) {
    if (erro instanceof ErroApi && erro.status === 401) {
      return null
    }
    throw erro
  }
}

export function useSessao(): Sessao {
  const sessao = useContext(ContextoSessao)
  if (sessao === null) {
    throw new Error('useSessao fora de ProvedorSessao')
  }
  return sessao
}
