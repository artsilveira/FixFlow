import type { FormEvent } from 'react'
import { Link, Navigate } from 'react-router'
import { api } from '../api'
import { useSessao } from '../sessao'
import { Botao, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'
import { TelaDeEntrada } from './TelaDeEntrada'

export function Cadastro() {
  const { usuario, entrar } = useSessao()
  const { enviando, erro, enviar } = useEnvio()

  if (usuario) {
    return <Navigate to="/" replace />
  }

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    const email = String(dados.get('email'))
    const senha = String(dados.get('senha'))
    void enviar(async () => {
      await api('/api/cadastro', {
        metodo: 'POST',
        corpo: {
          nomeEmpresa: dados.get('nomeEmpresa'),
          nomeDono: dados.get('nomeDono'),
          email,
          senha,
          fusoHorario: Intl.DateTimeFormat().resolvedOptions().timeZone,
        },
      })
      await entrar(email, senha)
    })
  }

  return (
    <TelaDeEntrada>
      <h1 className="estreita mb-2 text-4xl">Cadastre sua assistência</h1>
      <p className="mb-8 text-mudo">Você entra como dono e depois adiciona sua equipe.</p>
      <form onSubmit={aoEnviar}>
        <MensagemDeErro>{erro}</MensagemDeErro>
        <Campo rotulo="Nome da assistência" id="nomeEmpresa" maxLength={120} autoComplete="organization" required />
        <Campo rotulo="Seu nome" id="nomeDono" maxLength={120} autoComplete="name" required />
        <Campo rotulo="E-mail" id="email" type="email" maxLength={254} autoComplete="username" required />
        <Campo
          rotulo="Senha"
          id="senha"
          type="password"
          minLength={8}
          maxLength={64}
          autoComplete="new-password"
          dica="De 8 a 64 caracteres."
          required
        />
        <Botao type="submit" disabled={enviando}>
          Cadastrar e entrar
        </Botao>
      </form>
      <p className="mt-6 text-[15px] text-mudo">
        Já tem conta?{' '}
        <Link to="/entrar" className="font-semibold text-tapete underline">
          Entrar
        </Link>
      </p>
    </TelaDeEntrada>
  )
}
