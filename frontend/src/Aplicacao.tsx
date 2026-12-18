import type { ReactNode } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { Cadastro } from './autenticacao/Cadastro'
import { Entrar } from './autenticacao/Entrar'
import { TrocarSenha } from './autenticacao/TrocarSenha'
import { Clientes } from './clientes/Clientes'
import { DetalheCliente } from './clientes/DetalheCliente'
import { NovoCliente } from './clientes/NovoCliente'
import { Equipe } from './equipe/Equipe'
import { Acompanhamento } from './ordens/Acompanhamento'
import { ComprovanteOS } from './ordens/ComprovanteOS'
import { DetalheOS } from './ordens/DetalheOS'
import { NovaOS } from './ordens/NovaOS'
import { Ordens } from './ordens/Ordens'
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
      <Route path="/acompanhar/:token" element={<Acompanhamento />} />
      <Route
        element={
          <Protegida>
            <LayoutDoSistema />
          </Protegida>
        }
      >
        <Route index element={<Navigate to="/ordens" replace />} />
        <Route path="ordens" element={<Ordens />} />
        <Route path="ordens/nova" element={<NovaOS />} />
        <Route path="ordens/:id" element={<DetalheOS />} />
        <Route path="clientes" element={<Clientes />} />
        <Route path="clientes/novo" element={<NovoCliente />} />
        <Route path="clientes/:id" element={<DetalheCliente />} />
        <Route path="senha" element={<TrocarSenha />} />
        <Route path="equipe" element={<Equipe />} />
      </Route>
      <Route
        path="/ordens/:id/comprovante"
        element={
          <Protegida>
            <ComprovanteOS />
          </Protegida>
        }
      />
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
