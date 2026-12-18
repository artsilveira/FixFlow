import type { ReactNode } from 'react'
import { EtiquetaDaOS } from '../ordens/EtiquetaDaOS'

/** Layout das telas fora do sistema: a bancada à esquerda e o formulário à direita. */
export function TelaDeEntrada({ children }: { children: ReactNode }) {
  return (
    <div className="grid min-h-screen md:grid-cols-[5fr_6fr]">
      <aside
        className="flex flex-col justify-between gap-10 bg-tapete p-8 text-[#c9d7d3] md:p-12"
        style={{
          backgroundImage: 'radial-gradient(circle, rgb(255 255 255 / 0.07) 1px, transparent 1.4px)',
          backgroundSize: '18px 18px',
        }}
      >
        <p className="estreita text-3xl text-white">FixFlow</p>
        <div aria-hidden="true" className="hidden self-start md:block">
          <EtiquetaDaOS numero="0427" aparelho="iPhone 12, tela trincada" status="Aguardando aprovação" />
        </div>
        <p className="max-w-[34ch]">Do aparelho que chega no balcão até a entrega com garantia.</p>
      </aside>
      <main className="flex items-center px-6 py-12 md:px-16">
        <div className="w-full max-w-md">{children}</div>
      </main>
    </div>
  )
}
