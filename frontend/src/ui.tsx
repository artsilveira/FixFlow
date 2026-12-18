import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode, TextareaHTMLAttributes } from 'react'

/** Aparência comum de input, select e textarea. */
export const CLASSE_DO_CONTROLE = 'w-full rounded border-[1.5px] border-linha bg-white px-3.5 py-3 focus:border-grafite'

const VARIANTES = {
  primario: 'rounded bg-etiqueta px-5 py-3 text-grafite hover:bg-[#e3b422]',
  escuro: 'rounded bg-grafite px-5 py-3 text-white hover:bg-black',
  texto: 'rounded px-2 py-1 text-tapete hover:underline',
}

type PropsBotao = Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'className'> & { variante?: keyof typeof VARIANTES }

export function Botao({ variante = 'primario', type = 'button', ...props }: PropsBotao) {
  return (
    <button
      type={type}
      className={`cursor-pointer font-semibold disabled:cursor-default disabled:opacity-60 ${VARIANTES[variante]}`}
      {...props}
    />
  )
}

type PropsCampo = InputHTMLAttributes<HTMLInputElement> & { rotulo: string; id: string; dica?: string }

export function Campo({ rotulo, id, dica, ...props }: PropsCampo) {
  return (
    <div className="mb-5">
      <label htmlFor={id} className="mb-1.5 block text-[15px] font-semibold">
        {rotulo}
      </label>
      <input
        id={id}
        name={id}
        aria-describedby={dica ? `${id}-dica` : undefined}
        className={CLASSE_DO_CONTROLE}
        {...props}
      />
      {dica && (
        <p id={`${id}-dica`} className="mt-1 text-sm text-mudo">
          {dica}
        </p>
      )}
    </div>
  )
}

type PropsAreaDeTexto = TextareaHTMLAttributes<HTMLTextAreaElement> & { rotulo: string; id: string; dica?: string }

export function AreaDeTexto({ rotulo, id, dica, rows = 3, ...props }: PropsAreaDeTexto) {
  return (
    <div className="mb-5">
      <label htmlFor={id} className="mb-1.5 block text-[15px] font-semibold">
        {rotulo}
      </label>
      <textarea
        id={id}
        name={id}
        rows={rows}
        aria-describedby={dica ? `${id}-dica` : undefined}
        className={CLASSE_DO_CONTROLE}
        {...props}
      />
      {dica && (
        <p id={`${id}-dica`} className="mt-1 text-sm text-mudo">
          {dica}
        </p>
      )}
    </div>
  )
}

export function MensagemDeErro({ children }: { children: ReactNode }) {
  if (!children) {
    return null
  }
  return (
    <p role="alert" className="mb-5 border-l-4 border-alerta bg-white px-4 py-3 text-alerta">
      {children}
    </p>
  )
}
