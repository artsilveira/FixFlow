# ADR 0003: Autenticação por sessão com cookie e versão de sessão

- **Status:** aceito
- **Data:** 17/12/2026

## Contexto

Uma SPA React conversa com a própria API, no mesmo domínio. Desativar um funcionário, mudar seu papel ou trocar uma senha precisa valer imediatamente.

## Decisão

- **Sessão HTTP com cookie** `HttpOnly`, `Secure` e `SameSite`, gerenciada pelo Spring Security, com **CSRF ativo** nos endpoints internos. Senhas com bcrypt.
- A sessão fica **em memória** (uma instância da aplicação) e guarda apenas `usuario_id` e `versao_sessao`.
- **Um filtro recarrega o usuário a cada requisição autenticada** (consulta pela PK). Se ele estiver inativo, ou se a `versao_sessao` da sessão for diferente da do banco, a sessão é invalidada e a resposta é 401. Papel e `empresa_id` vêm sempre desse carregamento.
- `usuario.versao_sessao` é incrementada ao trocar a senha, ao ser redefinida pelo dono e ao desativar o usuário. Na troca da própria senha, a sessão atual recebe a nova versão e um novo id, e só ela continua válida.
- Com `deve_trocar_senha`, só o endpoint de troca de senha é permitido.
- Endpoints públicos (link do cliente, fase 2) se autenticam pelo token na URL, sem cookie, e ficam fora do CSRF.
- A sessão expira após **2 horas sem uso**. Requisições anônimas não criam sessão: o cache de requisições do Spring Security, que só serve ao login por formulário, fica desligado.
- **Limites de tentativas, em memória:**
  - por e-mail, 5 falhas de login em 15 minutos bloqueiam aquele e-mail até a janela vencer, inclusive com a senha certa;
  - por IP, 20 requisições por minuto somadas em login, cadastro e troca de senha, respondidas com 429 antes de qualquer cálculo de bcrypt.
- **O cadastro informa quando o e-mail já existe** (409). É um risco aceito: escondê-lo exigiria confirmação por e-mail, que está fora do escopo. O limite por IP torna cara a varredura de e-mails em massa. O login continua sem revelar quais e-mails existem.

## Alternativas descartadas

- **JWT com refresh token:** útil para APIs consumidas por terceiros ou por vários serviços. Aqui exigiria lista de revogação para logout e desativação imediatos, e exporia o token ao JavaScript.
- **Invalidação explícita pelo `SessionRegistry`:** depende de configuração frágil, falha em silêncio se mal configurada, não funciona com várias instâncias e não reflete mudança de papel.
- **Sessões no banco (Spring Session JDBC) ou Redis:** desnecessárias com uma instância. O custo aceito é que reiniciar o servidor desloga todos.

## Consequências

- Uma consulta indexada a mais por requisição, irrelevante nesta escala.
- Desativação, troca de senha e mudança de papel têm efeito na requisição seguinte.
- Escalar para várias instâncias exigirá mover a sessão para um armazenamento compartilhado; o filtro continua igual.
- Os limites de tentativas também são por instância e são zerados ao reiniciar. Com várias instâncias, a contagem iria para o banco ou para o proxy.
- Alguém que conheça o e-mail de um usuário pode bloquear o login dele por 15 minutos. É o preço de impedir que senhas sejam testadas sem fim.
- Atrás de um proxy reverso, o IP do cliente precisa vir dos cabeçalhos encaminhados (`server.forward-headers-strategy`). Sem isso, todos os clientes contam como um só IP.
