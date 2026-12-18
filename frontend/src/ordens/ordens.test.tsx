import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { ProvedorSessao } from '../sessao'
import { SEM_SESSAO, servidorFalso } from '../testes/servidorFalso'
import { Acompanhamento } from './Acompanhamento'
import { ComprovanteOS } from './ComprovanteOS'
import { DetalheOS } from './DetalheOS'
import { NovaOS } from './NovaOS'
import { Ordens } from './Ordens'

const DONO = { id: 1, nome: 'Ana', email: 'ana@central.com', papel: 'DONO', deveTrocarSenha: false }
const FUNCIONARIO = { ...DONO, id: 2, papel: 'FUNCIONARIO' }

const OS = {
  id: 10,
  numero: 7,
  status: 'RECEBIDA',
  resultado: null,
  defeitoRelatado: 'Não liga',
  estadoEntrada: 'Tela trincada',
  acessorios: null,
  diagnostico: null,
  previsaoEntrega: '2026-12-20',
  criadoEm: '2026-12-18T13:00:00Z',
  versao: 0,
  aparelho: {
    equipamentoId: 3,
    tipo: 'CELULAR',
    marca: 'Apple',
    modelo: 'iPhone 12',
    numeroSerie: null,
    clienteId: 5,
    clienteNome: 'Maria Souza',
    clienteTelefone: '11988887777',
  },
  historico: [
    {
      statusAnterior: null,
      statusNovo: 'RECEBIDA',
      observacao: null,
      usuarioNome: 'Ana',
      criadoEm: '2026-12-18T13:00:00Z',
    },
  ],
  orcamentos: [] as unknown[],
  entregueEm: null as string | null,
  garantiaDias: null as number | null,
  garantiaAte: null as string | null,
  retornoEmGarantia: null as unknown,
  linkPublico: null as unknown,
}

const EM_DIAGNOSTICO = { ...OS, status: 'EM_DIAGNOSTICO', diagnostico: 'Tela quebrada', versao: 2 }

const VERSAO_1 = {
  id: 40,
  numeroVersao: 1,
  status: 'ENVIADO',
  observacao: null,
  enviadoEm: '2026-12-18T14:00:00Z',
  decididoEm: null,
  canalDecisao: null,
  motivoRecusa: null,
  substituidoEm: null,
  itens: [
    { tipo: 'PECA', descricao: 'Tela original', quantidade: 1, valorUnitario: 450 },
    { tipo: 'SERVICO', descricao: 'Troca da tela', quantidade: 1, valorUnitario: 80.5 },
  ],
  total: 530.5,
}

function abrir(caminho: string) {
  document.cookie = 'XSRF-TOKEN=t'
  render(
    <MemoryRouter initialEntries={[caminho]}>
      <ProvedorSessao>
        <Routes>
          <Route path="/ordens" element={<Ordens />} />
          <Route path="/ordens/nova" element={<NovaOS />} />
          <Route path="/ordens/:id" element={<DetalheOS />} />
          <Route path="/ordens/:id/comprovante" element={<ComprovanteOS />} />
          <Route path="/acompanhar/:token" element={<Acompanhamento />} />
        </Routes>
      </ProvedorSessao>
    </MemoryRouter>,
  )
}

const corpoEnviado = (fetch: ReturnType<typeof servidorFalso>, metodo: string) =>
  JSON.parse(String(fetch.mock.calls.find(([, init]) => init?.method === metodo)![1]!.body))

describe('ordens de serviço', () => {
  it('lista as OS abertas com o número da etiqueta', async () => {
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens': {
        corpo: [
          {
            id: 10,
            numero: 7,
            status: 'EM_DIAGNOSTICO',
            resultado: null,
            marca: 'Apple',
            modelo: 'iPhone 12',
            clienteNome: 'Maria Souza',
            criadoEm: '2026-12-18T13:00:00Z',
            previsaoEntrega: '2026-12-20',
          },
        ],
      },
    })
    abrir('/ordens')

    expect(await screen.findByRole('link', { name: '0007' })).toHaveAttribute('href', '/ordens/10')
    expect(screen.getByRole('cell', { name: 'Em diagnóstico' })).toBeInTheDocument()
    expect(screen.getByText('20/12/2026')).toBeInTheDocument()
  })

  it('filtra a fila pela etapa e marca as atrasadas', async () => {
    const naFila = (id: number, status: string, previsaoEntrega: string | null) => ({
      id,
      numero: id,
      status,
      resultado: null,
      marca: 'Apple',
      modelo: `iPhone ${id}`,
      clienteNome: 'Maria Souza',
      criadoEm: '2026-12-18T13:00:00Z',
      previsaoEntrega,
    })
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens': { corpo: [naFila(3, 'EM_REPARO', '2020-01-10'), naFila(2, 'RECEBIDA', null)] },
    })
    abrir('/ordens')

    expect(await screen.findByText('Atrasada')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /Recebida/ }))

    expect(screen.getByRole('button', { name: /Recebida/ })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('link', { name: '0002' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: '0003' })).not.toBeInTheDocument()
  })

  it('busca em todas as OS, inclusive as entregues', async () => {
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens': { corpo: [] },
      'GET /api/ordens?busca=joao': {
        corpo: [
          {
            id: 9,
            numero: 9,
            status: 'ENTREGUE',
            resultado: 'REPARADO',
            marca: 'Samsung',
            modelo: 'S21',
            clienteNome: 'João',
            criadoEm: '2026-11-01T13:00:00Z',
            previsaoEntrega: null,
          },
        ],
      },
    })
    abrir('/ordens')

    await userEvent.type(await screen.findByLabelText('Buscar OS'), 'joao')

    expect(await screen.findByRole('link', { name: '0009' })).toBeInTheDocument()
    expect(screen.getByText('Entregue, reparado')).toBeInTheDocument()
  })

  it('abre a OS do aparelho escolhido e vai para ela', async () => {
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/clientes/5': {
        corpo: {
          cliente: { id: 5, nome: 'Maria Souza', telefone: '11988887777', email: null, observacoes: null },
          equipamentos: [{ id: 3, tipo: 'CELULAR', marca: 'Apple', modelo: 'iPhone 12', numeroSerie: null }],
        },
      },
      'POST /api/ordens': { status: 201, corpo: OS },
      'GET /api/ordens/10': { corpo: OS },
    })
    abrir('/ordens/nova?cliente=5&equipamento=3')

    await userEvent.type(await screen.findByLabelText('Defeito relatado pelo cliente'), 'Não liga')
    await userEvent.type(screen.getByLabelText('Estado do aparelho na entrada'), 'Tela trincada')
    await userEvent.click(screen.getByRole('button', { name: 'Abrir OS' }))

    expect(await screen.findByRole('heading', { name: 'OS 0007' })).toBeInTheDocument()
    expect(corpoEnviado(fetch, 'POST')).toMatchObject({
      equipamentoId: 3,
      defeitoRelatado: 'Não liga',
      estadoEntrada: 'Tela trincada',
      previsaoEntrega: null,
    })
  })

  it('envia a versão mostrada na tela e mostra a OS que voltou', async () => {
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: FUNCIONARIO },
      'GET /api/ordens/10': { corpo: OS },
      'POST /api/ordens/10/iniciar-diagnostico': { corpo: { ...OS, status: 'EM_DIAGNOSTICO', versao: 1 } },
    })
    abrir('/ordens/10')

    await userEvent.click(await screen.findByRole('button', { name: 'Iniciar diagnóstico' }))

    expect(await screen.findByRole('button', { name: 'Concluir sem conserto' })).toBeDisabled()
    expect(corpoEnviado(fetch, 'POST')).toEqual({ versao: 0 })
    expect(screen.queryByRole('button', { name: 'Cancelar OS' })).not.toBeInTheDocument()
  })

  it('com a OS alterada por outra pessoa, oferece recarregar', async () => {
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens/10': { corpo: OS },
      'POST /api/ordens/10/iniciar-diagnostico': {
        status: 409,
        corpo: {
          detail: 'A OS foi alterada por outra pessoa enquanto você a via. Recarregue para ver a versão atual.',
        },
      },
    })
    abrir('/ordens/10')

    await userEvent.click(await screen.findByRole('button', { name: 'Iniciar diagnóstico' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('alterada por outra pessoa')
    expect(screen.getByRole('button', { name: 'Recarregar a OS' })).toBeInTheDocument()
  })

  it('o dono cancela informando o motivo', async () => {
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens/10': { corpo: OS },
      'POST /api/ordens/10/cancelar': { corpo: { ...OS, status: 'CANCELADA', versao: 1 } },
    })
    abrir('/ordens/10')

    await userEvent.click(await screen.findByRole('button', { name: 'Cancelar OS' }))
    const formulario = screen.getByRole('form', { name: 'Cancelar OS' })
    await userEvent.type(within(formulario).getByLabelText('Motivo do cancelamento'), 'Cliente desistiu')
    await userEvent.click(within(formulario).getByRole('button', { name: 'Cancelar OS' }))

    expect(await screen.findByText('Sem diagnóstico registrado.')).toBeInTheDocument()
    expect(corpoEnviado(fetch, 'POST')).toEqual({ motivo: 'Cliente desistiu', versao: 0 })
  })

  it('monta o orçamento item a item e salva o rascunho', async () => {
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: FUNCIONARIO },
      'GET /api/ordens/10': { corpo: EM_DIAGNOSTICO },
      'PUT /api/ordens/10/orcamento/rascunho': {
        corpo: { ...EM_DIAGNOSTICO, versao: 3, orcamentos: [{ ...VERSAO_1, status: 'RASCUNHO', enviadoEm: null }] },
      },
    })
    abrir('/ordens/10')

    await userEvent.click(await screen.findByRole('button', { name: 'Fazer orçamento' }))
    const editor = screen.getByRole('form', { name: 'Editar orçamento' })
    await userEvent.type(within(editor).getByLabelText('Descrição'), 'Troca da tela')
    await userEvent.type(within(editor).getByLabelText('Valor (R$)'), '80.5')
    await userEvent.click(within(editor).getByRole('button', { name: 'Adicionar item' }))
    await userEvent.selectOptions(within(editor).getAllByLabelText('Tipo')[1], 'PECA')
    await userEvent.type(within(editor).getAllByLabelText('Descrição')[1], 'Tela original')
    await userEvent.type(within(editor).getAllByLabelText('Valor (R$)')[1], '450')
    expect(within(editor).getByText(/530,50/)).toBeInTheDocument()
    await userEvent.click(within(editor).getByRole('button', { name: 'Salvar rascunho' }))

    expect(await screen.findByRole('button', { name: 'Enviar ao cliente' })).toBeInTheDocument()
    expect(screen.queryByRole('form', { name: 'Editar orçamento' })).not.toBeInTheDocument()
    expect(corpoEnviado(fetch, 'PUT')).toEqual({
      versao: 2,
      observacao: '',
      itens: [
        { tipo: 'SERVICO', descricao: 'Troca da tela', quantidade: 1, valorUnitario: 80.5 },
        { tipo: 'PECA', descricao: 'Tela original', quantidade: 1, valorUnitario: 450 },
      ],
    })
  })

  it('registra a aprovação do cliente com o canal', async () => {
    const aguardando = { ...EM_DIAGNOSTICO, status: 'AGUARDANDO_APROVACAO', versao: 4, orcamentos: [VERSAO_1] }
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: FUNCIONARIO },
      'GET /api/ordens/10': { corpo: aguardando },
      'POST /api/ordens/10/orcamento/40/aprovar': {
        corpo: {
          ...aguardando,
          status: 'EM_REPARO',
          versao: 5,
          orcamentos: [
            { ...VERSAO_1, status: 'APROVADO', decididoEm: '2026-12-18T15:00:00Z', canalDecisao: 'TELEFONE' },
          ],
        },
      },
    })
    abrir('/ordens/10')

    expect(await screen.findByText('R$ 530,50')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Como o cliente respondeu'), 'TELEFONE')
    await userEvent.click(screen.getByRole('button', { name: 'Cliente aprovou' }))

    expect(await screen.findByText(/Aprovado por telefone/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Concluir reparo' })).toBeInTheDocument()
    expect(corpoEnviado(fetch, 'POST')).toEqual({ canal: 'TELEFONE', motivo: '', versao: 4 })
  })

  it('numa revisão durante o reparo, pede o motivo da nova versão', async () => {
    const aprovado = { ...VERSAO_1, status: 'APROVADO', decididoEm: '2026-12-18T15:00:00Z', canalDecisao: 'BALCAO' }
    const rascunho = { ...VERSAO_1, id: 41, numeroVersao: 2, status: 'RASCUNHO', enviadoEm: null }
    servidorFalso({
      'GET /api/auth/eu': { corpo: FUNCIONARIO },
      'GET /api/ordens/10': { corpo: { ...EM_DIAGNOSTICO, status: 'EM_REPARO', orcamentos: [rascunho, aprovado] } },
    })
    abrir('/ordens/10')

    expect(await screen.findByLabelText('Motivo da nova versão')).toBeRequired()
    expect(screen.getByRole('button', { name: 'Editar rascunho' })).toBeInTheDocument()
  })

  it('entrega o aparelho reparado e oferece abrir uma OS de garantia', async () => {
    const pronta = { ...EM_DIAGNOSTICO, status: 'AGUARDANDO_RETIRADA', resultado: 'REPARADO', versao: 6 }
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: FUNCIONARIO },
      'GET /api/ordens/10': { corpo: pronta },
      'POST /api/ordens/10/entregar': {
        corpo: {
          ...pronta,
          status: 'ENTREGUE',
          versao: 7,
          entregueEm: '2026-12-18T16:00:00Z',
          garantiaDias: 90,
          garantiaAte: '2027-03-18',
        },
      },
    })
    abrir('/ordens/10')

    await userEvent.click(await screen.findByRole('button', { name: 'Entregar ao cliente' }))
    expect(screen.getByText(/A garantia começa a contar hoje/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar entrega' }))

    expect(await screen.findByText('Garantia até 18/03/2027 (90 dias)')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Abrir OS de garantia' })).toHaveAttribute(
      'href',
      '/ordens/nova?cliente=5&equipamento=3&garantiaDe=10',
    )
    expect(corpoEnviado(fetch, 'POST')).toEqual({ observacao: '', versao: 6 })
  })

  it('avisa quando o retorno chega depois do fim da garantia', async () => {
    const fetch = servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/clientes/5': {
        corpo: {
          cliente: { id: 5, nome: 'Maria Souza', telefone: '11988887777', email: null, observacoes: null },
          equipamentos: [{ id: 3, tipo: 'CELULAR', marca: 'Apple', modelo: 'iPhone 12', numeroSerie: null }],
        },
      },
      'GET /api/ordens/10': { corpo: { ...OS, status: 'ENTREGUE', garantiaAte: '2020-01-31' } },
      'POST /api/ordens': { status: 201, corpo: { ...OS, id: 11, numero: 8 } },
      'GET /api/ordens/11': { corpo: { ...OS, id: 11, numero: 8 } },
    })
    abrir('/ordens/nova?cliente=5&equipamento=3&garantiaDe=10')

    expect(await screen.findByRole('heading', { name: 'Abrir OS de garantia' })).toBeInTheDocument()
    expect(screen.getByText(/terminou em 31\/01\/2020/)).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Defeito relatado pelo cliente'), 'Tela voltou a falhar')
    await userEvent.type(screen.getByLabelText('Estado do aparelho na entrada'), 'Sem danos novos')
    await userEvent.click(screen.getByRole('button', { name: 'Abrir OS' }))

    expect(await screen.findByRole('heading', { name: 'OS 0008' })).toBeInTheDocument()
    expect(corpoEnviado(fetch, 'POST')).toMatchObject({ equipamentoId: 3, osGarantiaDeId: 10 })
  })

  it('o comprovante traz a loja, a entrada, o orçamento aprovado e a garantia', async () => {
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/empresa': { corpo: { nome: 'Central do Celular', fusoHorario: 'America/Sao_Paulo' } },
      'GET /api/ordens/10': {
        corpo: {
          ...EM_DIAGNOSTICO,
          status: 'ENTREGUE',
          resultado: 'REPARADO',
          entregueEm: '2026-12-18T16:00:00Z',
          garantiaDias: 90,
          garantiaAte: '2027-03-18',
          orcamentos: [{ ...VERSAO_1, status: 'APROVADO', decididoEm: '2026-12-18T15:00:00Z', canalDecisao: 'BALCAO' }],
        },
      },
    })
    abrir('/ordens/10/comprovante')

    expect(await screen.findByText('0007')).toBeInTheDocument()
    expect(screen.getAllByText('Central do Celular')).toHaveLength(2)
    expect(screen.getByText('Tela trincada')).toBeInTheDocument()
    expect(screen.getByText('R$ 530,50')).toBeInTheDocument()
    expect(screen.getByText('18/03/2027')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Imprimir' })).toBeInTheDocument()
  })

  it('gera o link para o cliente e mostra o endereço uma única vez', async () => {
    const comLink = {
      ...OS,
      versao: 1,
      linkPublico: { criadoEm: '2026-12-18T13:00:00Z', expiraEm: '2027-01-17T13:00:00Z' },
    }
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens/10': { corpo: OS },
      'POST /api/ordens/10/link': (corpo) => {
        expect(corpo).toEqual({ versao: 0 })
        return { corpo: { token: 'abc123', os: comLink } }
      },
    })
    const usuario = userEvent.setup()
    abrir('/ordens/10')

    await usuario.click(await screen.findByRole('button', { name: 'Gerar link' }))

    expect(await screen.findByLabelText('Link de acompanhamento')).toHaveValue(
      `${window.location.origin}/acompanhar/abc123`,
    )
    await usuario.click(screen.getByRole('button', { name: 'Copiar link' }))
    expect(await screen.findByRole('button', { name: 'Link copiado' })).toBeInTheDocument()
    expect(await navigator.clipboard.readText()).toBe(`${window.location.origin}/acompanhar/abc123`)
  })

  it('com link ativo, mostra a validade e permite revogar', async () => {
    const comLink = {
      ...OS,
      versao: 1,
      linkPublico: { criadoEm: '2026-12-18T13:00:00Z', expiraEm: '2027-01-17T13:00:00Z' },
    }
    servidorFalso({
      'GET /api/auth/eu': { corpo: DONO },
      'GET /api/ordens/10': { corpo: comLink },
      'POST /api/ordens/10/link/revogar': { corpo: { ...OS, versao: 2 } },
    })
    abrir('/ordens/10')

    expect(await screen.findByText('17/01/2027')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Revogar link' }))

    expect(await screen.findByRole('button', { name: 'Gerar link' })).toBeInTheDocument()
  })

  it('o cliente vê a situação e o orçamento pelo link, sem login', async () => {
    servidorFalso({
      'GET /api/auth/eu': SEM_SESSAO,
      'GET /api/publico/os/abc123': {
        corpo: {
          loja: 'Central do Celular',
          numero: 7,
          marca: 'Apple',
          modelo: 'iPhone 12',
          status: 'AGUARDANDO_APROVACAO',
          resultado: null,
          previsaoEntrega: null,
          orcamento: { numeroVersao: 1, status: 'ENVIADO', observacao: null, itens: VERSAO_1.itens, total: 530.5 },
        },
      },
    })
    abrir('/acompanhar/abc123')

    expect(await screen.findByText('Central do Celular')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('aguarda a sua decisão')
    expect(screen.getByText('R$ 530,50')).toBeInTheDocument()
    expect(screen.getByText('Versão 1, aguardando a sua decisão')).toBeInTheDocument()
  })

  it('link inválido explica que é preciso pedir outro', async () => {
    servidorFalso({
      'GET /api/auth/eu': SEM_SESSAO,
      'GET /api/publico/os/velho': { status: 404, corpo: { status: 404 } },
    })
    abrir('/acompanhar/velho')

    expect(await screen.findByText(/Peça um novo à loja/)).toBeInTheDocument()
  })
})
