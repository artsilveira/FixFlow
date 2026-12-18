import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { api } from '../api'
import { useSessao } from '../sessao'
import { Botao, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'

export function TrocarSenha() {
  const { usuario, recarregar } = useSessao()
  const { enviando, erro, setErro, enviar } = useEnvio()
  const navegar = useNavigate()
  const obrigatoria = usuario?.deveTrocarSenha ?? false

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    const novaSenha = String(dados.get('novaSenha'))
    if (novaSenha !== dados.get('confirmacao')) {
      setErro('A confirmação não é igual à nova senha.')
      return
    }
    void enviar(async () => {
      await api('/api/auth/senha', { metodo: 'POST', corpo: { senhaAtual: dados.get('senhaAtual'), novaSenha } })
      await recarregar()
      navegar('/', { replace: true })
    })
  }

  return (
    <div className="max-w-md">
      <h1 className="estreita mb-2 text-4xl">{obrigatoria ? 'Escolha sua senha' : 'Trocar senha'}</h1>
      <p className="mb-8 text-mudo">
        {obrigatoria
          ? 'Você entrou com uma senha provisória. Escolha uma senha sua para continuar.'
          : 'As outras sessões abertas com a senha antiga são encerradas.'}
      </p>
      <form onSubmit={aoEnviar}>
        <MensagemDeErro>{erro}</MensagemDeErro>
        <Campo
          rotulo={obrigatoria ? 'Senha provisória' : 'Senha atual'}
          id="senhaAtual"
          type="password"
          autoComplete="current-password"
          required
        />
        <Campo
          rotulo="Nova senha"
          id="novaSenha"
          type="password"
          minLength={8}
          maxLength={64}
          autoComplete="new-password"
          dica="De 8 a 64 caracteres."
          required
        />
        <Campo rotulo="Confirme a nova senha" id="confirmacao" type="password" autoComplete="new-password" required />
        <Botao type="submit" disabled={enviando}>
          Salvar senha
        </Botao>
      </form>
    </div>
  )
}
