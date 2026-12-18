import { NavLink, Outlet } from 'react-router'
import { useSessao } from './sessao'

/** Moldura das telas internas: navegação à esquerda e a tela atual à direita. */
export function LayoutDoSistema() {
  const { usuario, sair } = useSessao()
  const bloqueado = usuario?.deveTrocarSenha ?? true

  return (
    <div className="grid min-h-screen grid-rows-[auto_1fr] md:grid-cols-[232px_minmax(0,1fr)] md:grid-rows-none">
      <nav aria-label="Principal" className="flex flex-wrap items-center gap-1 bg-tapete px-4 py-4 text-[#dce6e3] md:flex-col md:flex-nowrap md:items-stretch md:py-6">
        <p className="estreita px-3 text-2xl text-white">FixFlow</p>
        <p className="hidden px-3 text-sm text-[#a9bdb8] md:mb-6 md:block">{usuario?.nome}</p>
        {!bloqueado && (
          <>
            <ItemDoMenu para="/ordens">Ordens de serviço</ItemDoMenu>
            <ItemDoMenu para="/clientes">Clientes</ItemDoMenu>
            {usuario?.papel === 'DONO' && <ItemDoMenu para="/equipe">Equipe</ItemDoMenu>}
            <ItemDoMenu para="/senha">Trocar senha</ItemDoMenu>
          </>
        )}
        <button
          type="button"
          onClick={() => void sair()}
          className="ml-auto cursor-pointer rounded px-3 py-2.5 text-left font-medium hover:text-white md:mt-auto md:ml-0"
        >
          Sair
        </button>
      </nav>
      <main className="min-w-0 px-6 py-10 md:px-12">
        <Outlet />
      </main>
    </div>
  )
}

function ItemDoMenu({ para, children }: { para: string; children: string }) {
  return (
    <NavLink
      to={para}
      className={({ isActive }) =>
        `rounded px-3 py-2.5 font-medium ${
          isActive ? 'bg-tapete-claro text-white shadow-[inset_4px_0_0_var(--color-etiqueta)]' : 'hover:text-white'
        }`
      }
    >
      {children}
    </NavLink>
  )
}
