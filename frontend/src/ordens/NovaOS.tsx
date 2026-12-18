import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { api, mensagemDe } from '../api'
import { NOME_DO_TIPO, type Cliente, type Equipamento } from '../clientes/tipos'
import { AreaDeTexto, Botao, Campo, MensagemDeErro } from '../ui'
import { useEnvio } from '../useEnvio'
import { formatarData, hoje, numeroDaOS, type OrdemServico } from './tipos'

type Aparelho = { cliente: Cliente; equipamento: Equipamento; original: OrdemServico | null }

/**
 * Abre a OS de um aparelho já cadastrado: /ordens/nova?cliente=ID&equipamento=ID.
 * Com &garantiaDe=ID, abre um retorno em garantia daquela OS.
 */
export function NovaOS() {
  const [parametros] = useSearchParams()
  const clienteId = parametros.get('cliente')
  const equipamentoId = Number(parametros.get('equipamento'))
  const garantiaDe = parametros.get('garantiaDe')
  const [aparelho, setAparelho] = useState<Aparelho | null>(null)
  const [erroAoCarregar, setErroAoCarregar] = useState('')
  const { enviando, erro, enviar } = useEnvio()
  const navegar = useNavigate()

  useEffect(() => {
    Promise.all([
      api<{ cliente: Cliente; equipamentos: Equipamento[] }>(`/api/clientes/${clienteId}`),
      garantiaDe ? api<OrdemServico>(`/api/ordens/${garantiaDe}`) : null,
    ]).then(
      ([{ cliente, equipamentos }, original]) => {
        const equipamento = equipamentos.find((item) => item.id === equipamentoId)
        if (equipamento) {
          setAparelho({ cliente, equipamento, original })
        } else {
          setErroAoCarregar('Aparelho não encontrado para este cliente.')
        }
      },
      (falha) => setErroAoCarregar(mensagemDe(falha)),
    )
  }, [clienteId, equipamentoId, garantiaDe])

  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    const dados = new FormData(evento.currentTarget)
    void enviar(async () => {
      const os = await api<OrdemServico>('/api/ordens', {
        metodo: 'POST',
        corpo: {
          equipamentoId,
          osGarantiaDeId: garantiaDe ? Number(garantiaDe) : null,
          defeitoRelatado: dados.get('defeitoRelatado'),
          estadoEntrada: dados.get('estadoEntrada'),
          acessorios: dados.get('acessorios'),
          previsaoEntrega: dados.get('previsaoEntrega') || null,
          observacao: dados.get('observacao'),
        },
      })
      navegar(`/ordens/${os.id}`, { replace: true })
    })
  }

  if (!aparelho) {
    return <MensagemDeErro>{erroAoCarregar}</MensagemDeErro>
  }

  const { cliente, equipamento, original } = aparelho

  return (
    <div className="max-w-xl">
      <h1 className="estreita mb-2 text-4xl">{original?.garantiaAte ? 'Abrir OS de garantia' : 'Abrir OS'}</h1>
      {original?.garantiaAte && <AvisoDeGarantia numero={original.numero} garantiaAte={original.garantiaAte} />}
      <p className="mb-8 text-mudo">
        {NOME_DO_TIPO[equipamento.tipo]} {equipamento.marca} {equipamento.modelo} de{' '}
        <Link to={`/clientes/${cliente.id}`} className="font-semibold text-tapete hover:underline">
          {cliente.nome}
        </Link>
        . Defeito, estado e acessórios não podem ser alterados depois: descreva o aparelho como ele chegou.
      </p>
      <form onSubmit={aoEnviar}>
        <MensagemDeErro>{erro}</MensagemDeErro>
        <AreaDeTexto
          rotulo="Defeito relatado pelo cliente"
          id="defeitoRelatado"
          maxLength={2000}
          required
          autoFocus
        />
        <AreaDeTexto
          rotulo="Estado do aparelho na entrada"
          id="estadoEntrada"
          maxLength={2000}
          dica="Riscos, trincas, amassados, se liga ou não."
          required
        />
        <Campo rotulo="Acessórios deixados (opcional)" id="acessorios" maxLength={500} dica="Capinha, carregador, chip." />
        <Campo rotulo="Previsão de entrega (opcional)" id="previsaoEntrega" type="date" />
        <AreaDeTexto rotulo="Observação (opcional)" id="observacao" maxLength={2000} rows={2} />
        <Botao type="submit" disabled={enviando}>
          Abrir OS
        </Botao>
      </form>
    </div>
  )
}

/** Fora do prazo só avisa: a loja decide se atende como garantia. */
function AvisoDeGarantia({ numero, garantiaAte }: { numero: number; garantiaAte: string }) {
  const dentroDoPrazo = hoje() <= garantiaAte
  return (
    <p className={`mb-4 border-l-4 bg-white px-4 py-3 ${dentroDoPrazo ? 'border-tapete' : 'border-alerta'}`}>
      {dentroDoPrazo
        ? `Retorno em garantia da OS ${numeroDaOS(numero)}. A garantia vale até ${formatarData(garantiaAte)}.`
        : `A garantia da OS ${numeroDaOS(numero)} terminou em ${formatarData(garantiaAte)}. A OS pode ser aberta, mas fica marcada como fora do prazo.`}
    </p>
  )
}
