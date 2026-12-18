import type { FormEvent } from 'react'
import { Link, Navigate } from 'react-router'
import { useSessao } from '../sessao'
import { Botao, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'
import { TelaDeEntrada } from './TelaDeEntrada'

export function Entrar() {
  const { usuario, entrar } = useSessao()
  const { enviando, erro, enviar } = useEnvio()

  if (usuario) {
    return <Navigate to="/" replace />
  }

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    void enviar(() => entrar(String(dados.get('email')), String(dados.get('senha'))))
  }

  return (
    <TelaDeEntrada>
      <h1 className="estreita mb-2 text-4xl">Entrar</h1>
      <p className="mb-8 text-mudo">Use o e-mail cadastrado pelo dono da assistência.</p>
      <form onSubmit={aoEnviar}>
        <MensagemDeErro>{erro}</MensagemDeErro>
        <Campo rotulo="E-mail" id="email" type="email" autoComplete="username" required />
        <Campo rotulo="Senha" id="senha" type="password" autoComplete="current-password" required />
        <Botao type="submit" disabled={enviando}>
          Entrar
        </Botao>
      </form>
      <p className="mt-6 text-[15px] text-mudo">
        Primeira vez aqui?{' '}
        <Link to="/cadastro" className="font-semibold text-tapete underline">
          Cadastre sua assistência
        </Link>
      </p>
    </TelaDeEntrada>
  )
}
