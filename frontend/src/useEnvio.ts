import { useState } from 'react'
import { mensagemDe } from './api'

/** Estado de um formulário enviado à API: evita envio duplo e guarda a mensagem de erro. */
export function useEnvio() {
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState('')

  async function enviar(acao: () => Promise<void>) {
    setEnviando(true)
    setErro('')
    try {
      await acao()
    } catch (falha) {
      setErro(mensagemDe(falha))
    } finally {
      setEnviando(false)
    }
  }

  return { enviando, erro, setErro, enviar }
}
