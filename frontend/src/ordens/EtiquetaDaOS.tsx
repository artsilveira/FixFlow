type Props = {
  numero: string
  aparelho: string
  status: string
}

/** A etiqueta de serviço presa ao aparelho: a identidade visual de cada OS. */
export function EtiquetaDaOS({ numero, aparelho, status }: Props) {
  return (
    <div
      className="relative w-64 -rotate-4 bg-etiqueta py-5 pr-5 pl-11 text-grafite shadow-[0_10px_0_-4px_rgb(0_0_0/0.18)]"
      style={{ clipPath: 'polygon(14% 0, 100% 0, 100% 100%, 14% 100%, 0 50%)' }}
    >
      <span className="absolute top-1/2 left-5 -mt-1.5 size-3 rounded-full bg-tapete" />
      <p className="text-[64px] leading-[0.9] font-extrabold tabular-nums [font-stretch:62%]">{numero}</p>
      <p className="mt-1.5 text-[15px]">{aparelho}</p>
      <p className="text-[15px] font-bold">{status}</p>
    </div>
  )
}
