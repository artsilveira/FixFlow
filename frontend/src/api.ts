export class ErroApi extends Error {
  readonly status: number

  constructor(status: number, mensagem: string) {
    super(mensagem)
    this.status = status
  }
}

type Opcoes = { metodo?: 'GET' | 'POST' | 'PUT'; corpo?: unknown }

/**
 * Chamada à API no mesmo domínio. Requisições que alteram dados levam o token CSRF
 * do cookie XSRF-TOKEN no cabeçalho X-XSRF-TOKEN, como o backend exige.
 */
export async function api<T>(caminho: string, { metodo = 'GET', corpo }: Opcoes = {}): Promise<T> {
  const cabecalhos: Record<string, string> = { Accept: 'application/json' }
  if (metodo !== 'GET') {
    cabecalhos['X-XSRF-TOKEN'] = await tokenCsrf()
  }
  if (corpo !== undefined) {
    cabecalhos['Content-Type'] = 'application/json'
  }

  const resposta = await fetch(caminho, {
    method: metodo,
    headers: cabecalhos,
    body: corpo === undefined ? undefined : JSON.stringify(corpo),
  })
  if (!resposta.ok) {
    throw new ErroApi(resposta.status, await mensagemDeErro(resposta))
  }
  return resposta.status === 204 ? (undefined as T) : resposta.json()
}

async function tokenCsrf(): Promise<string> {
  const atual = lerCookie('XSRF-TOKEN')
  if (atual) {
    return atual
  }
  await fetch('/api/auth/csrf')
  return lerCookie('XSRF-TOKEN') ?? ''
}

function lerCookie(nome: string): string | undefined {
  const par = document.cookie.split('; ').find((cookie) => cookie.startsWith(nome + '='))
  return par === undefined ? undefined : decodeURIComponent(par.slice(nome.length + 1))
}

const MENSAGENS_PADRAO: Record<number, string> = {
  400: 'Confira os dados informados.',
  401: 'Sua sessão terminou. Entre de novo.',
  403: 'Esta ação não está disponível para o seu usuário.',
  404: 'Não encontrado.',
  429: 'Muitas tentativas. Aguarde alguns minutos.',
}

/** Mensagens que o Spring gera sozinho, em inglês, para erros de validação e de leitura do corpo. */
const DETALHES_DO_FRAMEWORK = new Set(['Invalid request content.', 'Failed to read request.'])

/** Usa o detail do problem+json quando é uma mensagem escrita pelo backend. */
async function mensagemDeErro(resposta: Response): Promise<string> {
  const padrao = MENSAGENS_PADRAO[resposta.status] ?? 'Não foi possível concluir. Tente de novo.'
  try {
    const { detail } = await resposta.json()
    return typeof detail === 'string' && !DETALHES_DO_FRAMEWORK.has(detail) ? detail : padrao
  } catch {
    return padrao
  }
}

export function mensagemDe(erro: unknown): string {
  return erro instanceof ErroApi ? erro.message : 'Sem conexão com o servidor. Tente de novo.'
}
