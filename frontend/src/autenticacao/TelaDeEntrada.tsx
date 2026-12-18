import type { ReactNode } from 'react'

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
        <EtiquetaDeServico />
        <p className="max-w-[34ch]">Do aparelho que chega no balcão até a entrega com garantia.</p>
      </aside>
      <main className="flex items-center px-6 py-12 md:px-16">
        <div className="w-full max-w-md">{children}</div>
      </main>
    </div>
  )
}

function EtiquetaDeServico() {
  return (
    <div
      aria-hidden="true"
      className="relative hidden w-64 -rotate-4 self-start bg-etiqueta py-5 pr-5 pl-11 text-grafite shadow-[0_10px_0_-4px_rgb(0_0_0/0.18)] md:block"
      style={{ clipPath: 'polygon(14% 0, 100% 0, 100% 100%, 14% 100%, 0 50%)' }}
    >
      <span className="absolute top-1/2 left-5 -mt-1.5 size-3 rounded-full bg-tapete" />
      <p className="text-[64px] leading-[0.9] font-extrabold tabular-nums [font-stretch:62%]">0427</p>
      <p className="mt-1.5 text-[15px]">iPhone 12, tela trincada</p>
      <p className="text-[15px] font-bold">Aguardando aprovação</p>
    </div>
  )
}
