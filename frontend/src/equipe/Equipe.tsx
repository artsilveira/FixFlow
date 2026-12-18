import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { api, mensagemDe } from '../api'
import { useSessao, type Papel } from '../sessao'
import { Botao, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'

type Membro = {
  id: number
  nome: string
  email: string
  papel: Papel
  ativo: boolean
  deveTrocarSenha: boolean
}

type SenhaParaRepassar = { nome: string; senha: string; nova: boolean }

const NOME_DO_PAPEL: Record<Papel, string> = { DONO: 'Dono', FUNCIONARIO: 'Funcionário' }

export function Equipe() {
  const { usuario } = useSessao()
  const [membros, setMembros] = useState<Membro[] | null>(null)
  const [adicionando, setAdicionando] = useState(false)
  const [senha, setSenha] = useState<SenhaParaRepassar | null>(null)
  const acao = useEnvio()

  const carregar = useCallback(async () => {
    setMembros(await api<Membro[]>('/api/usuarios'))
  }, [])

  const { setErro } = acao
  useEffect(() => {
    api<Membro[]>('/api/usuarios').then(setMembros, (erro) => setErro(mensagemDe(erro)))
  }, [setErro])

  function executar(caminho: string, corpo?: unknown) {
    setSenha(null)
    void acao.enviar(async () => {
      await api(caminho, { metodo: corpo === undefined ? 'POST' : 'PUT', corpo })
      await carregar()
    })
  }

  function gerarNovaSenha(membro: Membro) {
    if (!window.confirm(`Gerar uma senha provisória para ${membro.nome}? As sessões abertas dele serão encerradas.`)) {
      return
    }
    setSenha(null)
    void acao.enviar(async () => {
      const { senhaProvisoria } = await api<{ senhaProvisoria: string }>(`/api/usuarios/${membro.id}/senha-provisoria`, {
        metodo: 'POST',
      })
      setSenha({ nome: membro.nome, senha: senhaProvisoria, nova: false })
      await carregar()
    })
  }

  function desativar(membro: Membro) {
    if (window.confirm(`Desativar ${membro.nome}? Ele sai do sistema na hora e não consegue mais entrar.`)) {
      executar(`/api/usuarios/${membro.id}/desativar`)
    }
  }

  function acoesDe(membro: Membro) {
    if (membro.id === usuario?.id) {
      return <span className="text-mudo">Você</span>
    }
    if (!membro.ativo) {
      return (
        <Botao variante="texto" disabled={acao.enviando} onClick={() => executar(`/api/usuarios/${membro.id}/reativar`)}>
          Reativar
        </Botao>
      )
    }
    return (
      <div className="flex flex-wrap justify-end">
        <Botao
          variante="texto"
          disabled={acao.enviando}
          onClick={() =>
            executar(`/api/usuarios/${membro.id}/papel`, {
              papel: membro.papel === 'DONO' ? 'FUNCIONARIO' : 'DONO',
            })
          }
        >
          {membro.papel === 'DONO' ? 'Tornar funcionário' : 'Tornar dono'}
        </Botao>
        <Botao variante="texto" disabled={acao.enviando} onClick={() => gerarNovaSenha(membro)}>
          Nova senha
        </Botao>
        <Botao variante="texto" disabled={acao.enviando} onClick={() => desativar(membro)}>
          Desativar
        </Botao>
      </div>
    )
  }

  async function aoAdicionar(nome: string, senhaProvisoria: string) {
    setAdicionando(false)
    setSenha({ nome, senha: senhaProvisoria, nova: true })
    await carregar()
  }

  return (
    <div className="max-w-5xl">
      <div className="mb-7 flex flex-wrap items-end justify-between gap-6">
        <div>
          <h1 className="estreita text-4xl">Equipe</h1>
          <p className="mt-1.5 text-mudo">Quem pode entrar no sistema e o que cada pessoa pode fazer.</p>
        </div>
        {!adicionando && (
          <Botao
            onClick={() => {
              setSenha(null)
              setAdicionando(true)
            }}
          >
            Adicionar pessoa
          </Botao>
        )}
      </div>

      {adicionando && <NovoMembro aoAdicionar={aoAdicionar} aoCancelar={() => setAdicionando(false)} />}
      {senha && <AvisoDeSenha {...senha} />}
      <MensagemDeErro>{acao.erro}</MensagemDeErro>

      {membros && (
        <div className="overflow-x-auto">
          <table className="w-full border-collapse border border-linha bg-white">
            <thead>
              <tr className="border-b-[1.5px] border-grafite text-left text-sm text-mudo">
                <th className="px-4 py-3 font-semibold">Pessoa</th>
                <th className="px-4 py-3 font-semibold">Papel</th>
                <th className="px-4 py-3 font-semibold">Situação</th>
                <th className="px-4 py-3">
                  <span className="sr-only">Ações</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {membros.map((membro) => (
                <tr key={membro.id} className={`border-b border-linha ${membro.ativo ? '' : 'text-mudo'}`}>
                  <td className="px-4 py-3.5">
                    <span className="block font-semibold">{membro.nome}</span>
                    <span className="text-sm text-mudo">{membro.email}</span>
                  </td>
                  <td className="px-4 py-3.5">
                    <span
                      className={`inline-block rounded-sm border-[1.5px] border-grafite px-2.5 py-0.5 text-sm font-semibold ${
                        membro.papel === 'DONO' ? 'bg-grafite text-white' : ''
                      }`}
                    >
                      {NOME_DO_PAPEL[membro.papel]}
                    </span>
                  </td>
                  <td className="px-4 py-3.5 text-sm whitespace-nowrap">
                    <Situacao membro={membro} />
                  </td>
                  <td className="px-4 py-3.5 text-right text-sm">
                    {acoesDe(membro)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

function Situacao({ membro }: { membro: Membro }) {
  let texto = 'Ativo'
  let cor = 'bg-[#2f8f5b]'
  if (!membro.ativo) {
    texto = 'Desativado'
    cor = 'bg-[#9aa5a1]'
  } else if (membro.deveTrocarSenha) {
    texto = 'Aguardando primeiro acesso'
    cor = 'bg-etiqueta outline outline-[#a88412]'
  }
  return (
    <span className="inline-flex items-center gap-2">
      <span aria-hidden="true" className={`size-2 shrink-0 rounded-full ${cor}`} />
      {texto}
    </span>
  )
}

function NovoMembro({
  aoAdicionar,
  aoCancelar,
}: {
  aoAdicionar: (nome: string, senhaProvisoria: string) => Promise<void>
  aoCancelar: () => void
}) {
  const { enviando, erro, enviar } = useEnvio()

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    void enviar(async () => {
      const criado = await api<{ usuario: Membro; senhaProvisoria: string }>('/api/usuarios', {
        metodo: 'POST',
        corpo: { nome: dados.get('nome'), email: dados.get('email'), papel: dados.get('papel') },
      })
      await aoAdicionar(criado.usuario.nome, criado.senhaProvisoria)
    })
  }

  return (
    <form onSubmit={aoEnviar} aria-label="Adicionar pessoa" className="mb-7 max-w-xl border border-linha bg-white p-6">
      <MensagemDeErro>{erro}</MensagemDeErro>
      <Campo rotulo="Nome" id="nome" maxLength={120} required autoFocus />
      <Campo rotulo="E-mail" id="email" type="email" maxLength={254} required />
      <fieldset className="mb-6">
        <legend className="mb-1.5 text-[15px] font-semibold">Papel</legend>
        <label className="mr-6 inline-flex items-center gap-2">
          <input type="radio" name="papel" value="FUNCIONARIO" defaultChecked className="accent-tapete" />
          Funcionário
        </label>
        <label className="inline-flex items-center gap-2">
          <input type="radio" name="papel" value="DONO" className="accent-tapete" />
          Dono
        </label>
        <p className="mt-1 text-sm text-mudo">O dono também gerencia a equipe.</p>
      </fieldset>
      <div className="flex gap-3">
        <Botao type="submit" disabled={enviando}>
          Adicionar
        </Botao>
        <Botao variante="texto" onClick={aoCancelar}>
          Cancelar
        </Botao>
      </div>
    </form>
  )
}

function AvisoDeSenha({ nome, senha, nova }: SenhaParaRepassar) {
  return (
    <div role="status" className="mb-7 max-w-2xl border-l-4 border-etiqueta bg-aviso px-5 py-4">
      <p className="font-semibold">
        {nova ? `${nome} foi adicionado.` : `Nova senha provisória de ${nome}.`} Passe esta senha para ele:
      </p>
      <p className="estreita my-1 text-3xl tracking-[0.06em] tabular-nums select-all">{senha}</p>
      <p>Ela não aparece de novo. No primeiro acesso, ele escolhe uma senha própria.</p>
    </div>
  )
}
