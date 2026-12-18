import type { ReactNode } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { Cadastro } from './autenticacao/Cadastro'
import { Entrar } from './autenticacao/Entrar'
import { TrocarSenha } from './autenticacao/TrocarSenha'
import { Equipe } from './equipe/Equipe'
import { LayoutDoSistema } from './LayoutDoSistema'
import { ProvedorSessao, useSessao } from './sessao'

export function Aplicacao() {
  return (
    <BrowserRouter>
      <ProvedorSessao>
        <Rotas />
      </ProvedorSessao>
    </BrowserRouter>
  )
}

export function Rotas() {
  return (
    <Routes>
      <Route path="/entrar" element={<Entrar />} />
      <Route path="/cadastro" element={<Cadastro />} />
      <Route
        element={
          <Protegida>
            <LayoutDoSistema />
          </Protegida>
        }
      >
        <Route index element={<Inicio />} />
        <Route path="senha" element={<TrocarSenha />} />
        <Route path="equipe" element={<Equipe />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}

/** Exige sessão; quem precisa trocar a senha só chega à tela de troca, como no backend. */
function Protegida({ children }: { children: ReactNode }) {
  const { usuario, carregando } = useSessao()
  const { pathname } = useLocation()

  if (carregando) {
    return null
  }
  if (!usuario) {
    return <Navigate to="/entrar" replace />
  }
  if (usuario.deveTrocarSenha && pathname !== '/senha') {
    return <Navigate to="/senha" replace />
  }
  return children
}

/** Enquanto as ordens de serviço não existem, o dono começa pela equipe. */
function Inicio() {
  const { usuario } = useSessao()
  if (usuario?.papel === 'DONO') {
    return <Navigate to="/equipe" replace />
  }
  return (
    <div className="max-w-xl">
      <h1 className="estreita mb-2 text-4xl">Olá, {usuario?.nome}</h1>
      <p className="text-mudo">As ordens de serviço chegam nas próximas versões do FixFlow.</p>
    </div>
  )
}
