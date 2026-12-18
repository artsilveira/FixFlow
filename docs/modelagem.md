# Modelagem do FixFlow

Modelagem congelada em 17/12/2026, antes do início da implementação. As razões das decisões principais estão nos [ADRs](adr/). Este documento descreve **o que** o sistema garante; os ADRs explicam **por quê**.

Cada tabela é criada por migration na fase em que é usada. Nada é criado por precaução.

## Escopo

| Fase | Conteúdo |
|---|---|
| 1. Núcleo | Empresa e usuários (dono e funcionários), clientes, equipamentos, ordem de serviço com registro de entrada e diagnóstico, máquina de estados com histórico, orçamento versionado com decisão registrada pelo funcionário, entrega e garantia, fila, busca e comprovante impresso |
| 2. Portal do cliente | Link público de acompanhamento e aprovação ou recusa do orçamento pelo link |
| 3. Estoque e indicadores | Peças com saldo, consumo real registrado na OS, indicadores calculados com os dados existentes |

Fora do escopo: cobrança e planos, e-mail e notificações, integração com WhatsApp, fotos, nota fiscal, financeiro e caixa, várias lojas por empresa, app nativo e **senha de desbloqueio do aparelho** (nunca é armazenada).

Recorte do domínio: celulares e eletrônicos pequenos, entregues no balcão.

---

## 1. Máquina de estados da OS

### Estados

| Estado | Significado |
|---|---|
| `RECEBIDA` | O aparelho deu entrada |
| `EM_DIAGNOSTICO` | O técnico está avaliando |
| `AGUARDANDO_APROVACAO` | Existe um orçamento enviado esperando decisão |
| `EM_REPARO` | Orçamento aprovado, conserto em andamento |
| `AGUARDANDO_RETIRADA` | Aparelho pronto para devolver, consertado ou não |
| `ENTREGUE` | Devolvido ao cliente (final) |
| `CANCELADA` | Encerrada fora do fluxo normal (final) |

Recusa e "sem conserto" não são estados. Em `AGUARDANDO_RETIRADA` e `ENTREGUE`, o campo `resultado` diz o porquê: `REPARADO`, `RECUSADO` ou `SEM_CONSERTO`.

### Transições

"Qualquer" significa `DONO` ou `FUNCIONARIO`.

| De | Para | Quem | Observação | Efeitos na mesma transação |
|---|---|---|---|---|
| (criação) | `RECEBIDA` | Qualquer | Opcional | Número da OS e histórico |
| `RECEBIDA` | `EM_DIAGNOSTICO` | Qualquer | Opcional | Histórico |
| `EM_DIAGNOSTICO` | `AGUARDANDO_APROVACAO` | Qualquer | Opcional | Envia a versão 1 do orçamento |
| `EM_DIAGNOSTICO` | `AGUARDANDO_RETIRADA` (`SEM_CONSERTO`) | Qualquer | Diagnóstico obrigatório | |
| `AGUARDANDO_APROVACAO` | `EM_REPARO` | Qualquer, ou o cliente pelo link | Opcional | Versão passa a `APROVADO` |
| `AGUARDANDO_APROVACAO` | `AGUARDANDO_RETIRADA` (`RECUSADO`) | Qualquer, ou o cliente pelo link | Motivo opcional | Versão passa a `RECUSADO` |
| `EM_REPARO` | `AGUARDANDO_APROVACAO` | Qualquer | **Obrigatória** | Substitui a versão vigente e envia o rascunho |
| `EM_REPARO` | `AGUARDANDO_RETIRADA` (`REPARADO` ou `SEM_CONSERTO`) | Qualquer | Opcional | Devoluções de peças opcionais |
| `AGUARDANDO_RETIRADA` (`RECUSADO`) | `AGUARDANDO_APROVACAO` | Qualquer | **Obrigatória** | Substitui e envia; `resultado` volta a nulo |
| `AGUARDANDO_RETIRADA` | `ENTREGUE` | Qualquer | Opcional | `entregue_em`; se `REPARADO`, `garantia_dias` e `garantia_ate`; revoga o link |
| `RECEBIDA`, `EM_DIAGNOSTICO`, `AGUARDANDO_APROVACAO`, `EM_REPARO` | `CANCELADA` | **Só `DONO`** | **Obrigatória** | Devoluções de peças escolhidas; revoga o link |

Qualquer outra transição é proibida e responde 409. Em particular:

- Nada sai de `ENTREGUE` ou `CANCELADA`. Um problema depois da entrega vira uma **nova OS de garantia**.
- Não se cancela em `AGUARDANDO_RETIRADA`: o trabalho terminou e a saída correta é a entrega.
- Não se pula o diagnóstico.
- Um orçamento recusado nunca é aprovado depois. Se o cliente mudar de ideia, envia-se uma nova versão.

A máquina de estados é um `enum` Java com as transições permitidas, coberto por testes unitários de todos os pares (permitidos e proibidos). O banco não valida transições, mas valida as invariantes de cada estado (seção 3).

---

## 2. Tabelas

### Convenções

- PK `bigint generated always as identity`. O isolamento não depende de ids imprevisíveis (ver [ADR 0002](adr/0002-multi-tenancy-por-empresa.md)).
- `timestamptz` para instantes, `date` para datas locais da loja, `numeric(12,2)` para dinheiro.
- Enums como `text NOT NULL` com `CHECK (... IN (...))`, e não o tipo `ENUM` do PostgreSQL. Só `resultado` e `canal_decisao` aceitam nulo.
- Toda tabela de tenant tem `empresa_id bigint NOT NULL REFERENCES empresa` e, quando é referenciada, `UNIQUE (id, empresa_id)`. **Toda FK entre tabelas de tenant é composta com `empresa_id`**, inclusive as que apontam para `usuario`.
- `ON DELETE RESTRICT` em todas as FKs. Nenhuma exclusão física de dados de negócio. A única exceção são os itens de um orçamento em `RASCUNHO`.
- Texto obrigatório: `NOT NULL` e `CHECK (btrim(x) <> '')`.
- Constraints têm nome (`<tabela>_<regra>_ck`, `_uk`), para que erros e testes identifiquem a regra violada.

Nas tabelas abaixo, `?` marca coluna que aceita nulo.

### Fase 1

**`empresa`**

| Campo | Tipo | Regras |
|---|---|---|
| `id` | bigint | PK |
| `nome` | text | obrigatório |
| `fuso_horario` | text | padrão `America/Sao_Paulo`; definido no cadastro e **não editável** |
| `garantia_padrao_dias` | int | padrão 90, `> 0` |
| `proximo_numero_os` | bigint | padrão 1, `> 0` |
| `criado_em` | timestamptz | |

O `fuso_horario` é validado no Java, no cadastro: aceita apenas identificadores regionais IANA no formato `Área/Local` (como `America/Sao_Paulo`), na forma canônica e presentes na lista de zonas suportadas pelo Java. Rejeita offsets fixos (`-03:00`, `Z`, `UTC-03:00`, `GMT-3`), as zonas `Etc/` (`Etc/GMT+3`, `Etc/UTC`), os aliases `UTC`, `GMT` e `UT`, abreviações (`BRT`) e qualquer valor fora da lista.

**`usuario`**

| Campo | Tipo | Regras |
|---|---|---|
| `id` | bigint | PK |
| `empresa_id` | bigint | FK `empresa` |
| `nome` | text | obrigatório |
| `email` | text | obrigatório; **único no sistema** em `lower(email)` |
| `senha_hash` | text | obrigatório |
| `papel` | text | `DONO` ou `FUNCIONARIO` |
| `ativo` | boolean | padrão true |
| `deve_trocar_senha` | boolean | |
| `versao_sessao` | int | padrão 0, `>= 0` |
| `criado_em` | timestamptz | |

`UNIQUE (id, empresa_id)`. O e-mail é único globalmente porque o login identifica o usuário e, por ele, a empresa. Uma pessoa não pertence a duas empresas.

**`cliente`**: `id`, `empresa_id`, `nome`, `telefone` (só dígitos, `CHECK (telefone ~ '^[0-9]{10,13}$')`), `email`?, `observacoes`?, `criado_em`, `atualizado_em`. Índice `(empresa_id, telefone)`. Telefone **não** é único: famílias compartilham número.

**`equipamento`**: `id`, `empresa_id`, `cliente_id` (FK composta, imutável), `tipo` (`CELULAR`, `TABLET`, `NOTEBOOK`, `CONSOLE`, `OUTRO`), `marca`, `modelo`, `numero_serie`? (IMEI ou número de série), `criado_em`. Índices `(empresa_id, numero_serie)` e `(cliente_id)`.

**`ordem_servico`**

| Campo | Tipo | Regras |
|---|---|---|
| `id` | bigint | PK |
| `empresa_id` | bigint | |
| `numero` | bigint | `UNIQUE (empresa_id, numero)` |
| `equipamento_id` | bigint | FK composta |
| `status` | text | os 7 estados |
| `resultado`? | text | `REPARADO`, `RECUSADO` ou `SEM_CONSERTO` |
| `defeito_relatado` | text | obrigatório, imutável |
| `estado_entrada` | text | obrigatório, imutável |
| `acessorios`? | text | imutável |
| `diagnostico`? | text | |
| `previsao_entrega`? | date | |
| `os_garantia_de_id`? | bigint | FK composta para `ordem_servico` |
| `garantia_dias`? | int | gravado na entrega, depois imutável |
| `garantia_ate`? | date | gravado na entrega, depois imutável |
| `entregue_em`? | timestamptz | gravado na entrega, depois imutável |
| `criado_por` | bigint | FK composta para `usuario` |
| `criado_em`, `atualizado_em` | timestamptz | |
| `versao` | int | lock otimista |

Índices `(empresa_id, status)` (fila) e `(equipamento_id)` (histórico do aparelho).

Defeito relatado, estado de entrada e acessórios são a "foto" do momento em que o aparelho chegou e não podem ser editados. Uma correção vira observação no histórico.

**`historico_os`** (somente inserção): `id`, `empresa_id`, `ordem_servico_id` (FK composta), `status_anterior`?, `status_novo`, `observacao`?, `usuario_id`? (FK composta; nulo quando a ação veio do link público), `origem` (`INTERNO` ou `LINK_PUBLICO`), `criado_em`. Índice `(ordem_servico_id, criado_em)`. Trigger rejeita `UPDATE` e `DELETE`.

**`orcamento`**

| Campo | Tipo | Regras |
|---|---|---|
| `id` | bigint | PK |
| `empresa_id` | bigint | |
| `ordem_servico_id` | bigint | FK composta |
| `numero_versao` | int | `> 0`; `UNIQUE (ordem_servico_id, numero_versao)` |
| `status` | text | `RASCUNHO`, `ENVIADO`, `APROVADO` ou `RECUSADO` |
| `observacao`? | text | |
| `enviado_em`? | timestamptz | |
| `decidido_em`? | timestamptz | |
| `canal_decisao`? | text | `BALCAO`, `TELEFONE`, `MENSAGEM` ou `LINK_PUBLICO` |
| `decisao_registrada_por`? | bigint | FK composta para `usuario`; nulo quando a decisão veio do link |
| `motivo_recusa`? | text | |
| `substituido_em`? | timestamptz | a versão deixou de ser a vigente |
| `criado_por` | bigint | FK composta para `usuario` |
| `criado_em` | timestamptz | |

Índices parciais únicos:
- **A**, um orçamento em aberto por OS: `(ordem_servico_id) WHERE status IN ('RASCUNHO','ENVIADO')`.
- **B**, um aprovado vigente por OS: `(ordem_servico_id) WHERE status = 'APROVADO' AND substituido_em IS NULL`.

O total não é armazenado: é a soma dos itens, que ficam congelados depois do envio.

**`orcamento_item`**: `id`, `empresa_id`, `orcamento_id` (FK composta), `tipo` (`SERVICO` ou `PECA`), `descricao` (obrigatória), `quantidade` (int, `> 0`), `valor_unitario` (numeric(12,2), `>= 0`). Os itens são descritivos e não se ligam ao estoque.

### Fase 2

**`acesso_publico`**: `id`, `empresa_id`, `ordem_servico_id` (FK composta), `token_hash` (bytea, `UNIQUE`, `length = 32`), `criado_em`, `expira_em`, `revogado_em`?, `criado_por` (FK composta). `CHECK (expira_em > criado_em)` e `CHECK (revogado_em IS NULL OR revogado_em >= criado_em)`. Índice parcial único: `(ordem_servico_id) WHERE revogado_em IS NULL`.

### Fase 3

**`peca`**: `id`, `empresa_id`, `nome`, `codigo`?, `saldo` (int, padrão 0, `CHECK (saldo >= 0)`), `criado_em`. `UNIQUE (empresa_id, codigo)` (nulos não conflitam).

**`movimento_estoque`** (somente inserção): `id`, `empresa_id`, `peca_id` (FK composta), `tipo` (`ENTRADA`, `SAIDA_OS`, `DEVOLUCAO_OS`, `AJUSTE`), `quantidade` (int, com sinal), `ordem_servico_id`? (FK composta), `observacao`?, `usuario_id` (FK composta), `criado_em`. Índices `(peca_id, criado_em)` e `(ordem_servico_id, peca_id)`. Trigger rejeita `UPDATE` e `DELETE`.

### Relacionamentos

| Relação | Cardinalidade |
|---|---|
| `empresa` → `usuario`, `cliente`, `peca` | 1:N |
| `cliente` → `equipamento` | 1:N |
| `equipamento` → `ordem_servico` | 1:N |
| `ordem_servico` → `historico_os`, `orcamento`, `acesso_publico` | 1:N |
| `ordem_servico` → `ordem_servico` (garantia) | 0..1:N |
| `orcamento` → `orcamento_item` | 1:N |
| `peca` → `movimento_estoque` | 1:N |
| `ordem_servico` → `movimento_estoque` | 0..1:N |
| `usuario` → registros que criou ou decidiu | 1:N (0..1 onde a coluna aceita nulo) |

---

## 3. Invariantes no banco (CHECK)

Um `CHECK` só rejeita quando a expressão dá `FALSE`; se der `NULL`, a linha passa. Por isso todas as invariantes usam apenas `IS NULL`, `IS NOT NULL`, `IS [NOT] DISTINCT FROM`, colunas `NOT NULL` e `CASE ... ELSE false`. A forma `(A) = (B)` expressa "se e somente se" e nunca resulta em `NULL`. Ver [ADR 0005](adr/0005-integridade-no-banco-e-na-aplicacao.md).

**`ordem_servico`**
- `(resultado IS NOT NULL) = (status IN ('AGUARDANDO_RETIRADA','ENTREGUE'))`
- `(entregue_em IS NOT NULL) = (status = 'ENTREGUE')`
- `(garantia_dias IS NOT NULL) = (status = 'ENTREGUE' AND resultado IS NOT DISTINCT FROM 'REPARADO')`
- `(garantia_ate IS NOT NULL) = (status = 'ENTREGUE' AND resultado IS NOT DISTINCT FROM 'REPARADO')`
- `garantia_dias IS NULL OR garantia_dias > 0`
- `status IN ('RECEBIDA','EM_DIAGNOSTICO','CANCELADA') OR (diagnostico IS NOT NULL AND btrim(diagnostico) <> '')`
- `os_garantia_de_id IS NULL OR os_garantia_de_id <> id`

| Estado | `resultado` | `diagnostico` | `entregue_em` | `garantia_dias`, `garantia_ate` |
|---|---|---|---|---|
| `RECEBIDA`, `EM_DIAGNOSTICO` | nulo | livre | nulo | nulos |
| `AGUARDANDO_APROVACAO`, `EM_REPARO` | nulo | obrigatório | nulo | nulos |
| `AGUARDANDO_RETIRADA` | obrigatório | obrigatório | nulo | nulos |
| `ENTREGUE` com `REPARADO` | `REPARADO` | obrigatório | obrigatório | obrigatórios |
| `ENTREGUE` com outro resultado | obrigatório | obrigatório | obrigatório | nulos |
| `CANCELADA` | nulo | livre | nulo | nulos |

**`historico_os`**
- `(status_anterior IS NULL) = (status_novo = 'RECEBIDA')`
- `status_anterior IS DISTINCT FROM status_novo`
- `(usuario_id IS NULL) = (origem = 'LINK_PUBLICO')`
- Observação obrigatória (`IS NOT NULL AND btrim <> ''`) quando `status_novo = 'CANCELADA'`, ou quando `status_novo = 'AGUARDANDO_APROVACAO'` e `status_anterior IN ('EM_REPARO','AGUARDANDO_RETIRADA')`.

**`orcamento`**
- `(enviado_em IS NULL) = (status = 'RASCUNHO')`
- `(decidido_em IS NULL) = (status IN ('RASCUNHO','ENVIADO'))`
- `(canal_decisao IS NULL) = (decidido_em IS NULL)`
- `(decisao_registrada_por IS NULL) = (decidido_em IS NULL OR canal_decisao IS NOT DISTINCT FROM 'LINK_PUBLICO')`
- `motivo_recusa IS NULL OR status = 'RECUSADO'`
- `substituido_em IS NULL OR status IN ('APROVADO','RECUSADO')`

**`movimento_estoque`**
- `CASE tipo WHEN 'ENTRADA' THEN quantidade > 0 WHEN 'DEVOLUCAO_OS' THEN quantidade > 0 WHEN 'SAIDA_OS' THEN quantidade < 0 WHEN 'AJUSTE' THEN quantidade <> 0 ELSE false END`
- `(ordem_servico_id IS NOT NULL) = (tipo IN ('SAIDA_OS','DEVOLUCAO_OS'))`
- `tipo <> 'AJUSTE' OR (observacao IS NOT NULL AND btrim(observacao) <> '')`

### O que fica na aplicação, de propósito

Regras que cruzam tabelas ou dependem de dados externos exigiriam triggers. Ficam no Java, cobertas por testes:

- validade das transições de estado;
- `EM_REPARO` exige um orçamento aprovado vigente;
- itens congelados depois do envio do orçamento;
- campos imutáveis: `defeito_relatado`, `estado_entrada`, `acessorios`, `equipamento.cliente_id` (não atualizáveis desde a criação) e `garantia_dias`, `garantia_ate`, `entregue_em` (preenchidos uma única vez, na entrega, por um método de domínio que recusa se já estiverem preenchidos);
- a fórmula de `garantia_ate` (depende do fuso da empresa, que está em outra tabela);
- devolução de peça limitada ao consumo líquido da OS, e nenhum movimento de estoque em OS final;
- peça criada com saldo 0;
- regras da OS de garantia;
- validação do fuso horário.

---

## 4. Regras de negócio

### Numeração da OS

Na transação que cria a OS: `UPDATE empresa SET proximo_numero_os = proximo_numero_os + 1 WHERE id = ? RETURNING proximo_numero_os - 1`. O `UPDATE` trava a linha da empresa: duas OS da mesma loja são numeradas uma de cada vez, e lojas diferentes não se afetam. Se a transação falhar, o contador volta junto e a numeração não tem buracos. `UNIQUE (empresa_id, numero)` é a rede de segurança.

### Orçamento

- Um rascunho só pode ser criado com a OS em `EM_DIAGNOSTICO`, `EM_REPARO` ou `AGUARDANDO_RETIRADA` com `RECUSADO`. Existe no máximo um rascunho por OS: "novo orçamento" abre o rascunho existente.
- Só o `RASCUNHO` é editável (inclusive a exclusão dos seus itens). Ao enviar, os itens congelam.
- Uma revisão cria a versão N+1 em rascunho. No envio, a versão anterior recebe `substituido_em` e mantém seu status, `decidido_em` e canal.
- Só a versão `ENVIADO` pode ser decidida. Como o índice A permite uma só por OS, ela é sempre a mais recente.
- Um orçamento enviado com erro não é editado nem retirado: registra-se a recusa e envia-se uma nova versão.
- Orçamentos em `RASCUNHO` ou `ENVIADO` de uma OS encerrada ficam congelados como estão. Indicadores consideram apenas versões decididas.

| Passo | Linha alterada | Índice A | Índice B |
|---|---|---|---|
| Cria v1 | v1 `RASCUNHO` | 1 | 0 |
| Envia v1 | v1 `ENVIADO` | 1 | 0 |
| Aprova v1 | v1 `APROVADO` | 0 | 1 |
| Cria v2 (revisão) | v2 `RASCUNHO` | 1 | 1 |
| Envia v2 | 1º v1 recebe `substituido_em`; 2º v2 `ENVIADO` | 1 | 0 |
| Aprova v2 | v2 `APROVADO` | 0 | 1 |

### Decisão do orçamento

- **Presencial (fase 1):** o funcionário registra a decisão e o canal (`BALCAO`, `TELEFONE` ou `MENSAGEM`). `decisao_registrada_por` guarda quem registrou.
- **Online (fase 2):** o cliente decide pelo link. Fica `canal_decisao = LINK_PUBLICO`, `decisao_registrada_por` nulo e `origem = LINK_PUBLICO` no histórico. A requisição carrega o `orcamento_id` que o cliente está vendo.

### Histórico

Registra toda transição de status (quem, quando, origem, observação). As versões do orçamento também são histórico. Não há auditoria campo a campo: os campos relevantes numa disputa são imutáveis.

### Garantia

- Existe só quando o resultado é `REPARADO` e começa na entrega.
- Na entrega, na mesma transação: `garantia_dias` recebe `empresa.garantia_padrao_dias` e `garantia_ate` recebe `data_local(entregue_em) + garantia_dias`.
- `data_local(entregue_em)` é a data de `entregue_em` no fuso da empresa: em Java, `entregueEm.atZone(zona).toLocalDate()`.
- `garantia_ate` é o último dia coberto, inclusive (exclui o dia de início e inclui o último). Entregue em 01/03 com 90 dias, a garantia vale até 30/05.
- Os dois valores são gravados uma vez e nunca recalculados. Mudar o padrão da empresa não altera OS antigas.
- **OS de garantia:** nova OS com `os_garantia_de_id` apontando a original, que precisa estar `ENTREGUE` com `REPARADO`, e com o mesmo equipamento. Está dentro do prazo se a data local da sua criação for menor ou igual ao `garantia_ate` da original. Fora do prazo, o sistema avisa e não bloqueia.

### Link público (fase 2)

- Token de 32 bytes gerado com `SecureRandom`, codificado em base64url, mostrado uma única vez. O banco guarda só o SHA-256.
- Validade de 30 dias. Revogação manual, e automática na entrega e no cancelamento. Gerar um novo link revoga o anterior.
- Token inválido, expirado ou revogado recebe sempre a mesma resposta 404.
- A página mostra só o nome da loja, o número da OS, o modelo do aparelho, o status e os itens da versão enviada. Nenhum dado pessoal do cliente.
- Limite de requisições por IP nos endpoints públicos.

### Estoque (fase 3)

- **Invariante:** para toda peça, `saldo = SUM(movimento_estoque.quantidade)`.
- Toda alteração de saldo é exatamente: `UPDATE peca SET saldo = saldo + :q WHERE id = :peca AND empresa_id = :empresa AND saldo + :q >= 0` (precisa afetar uma linha), seguido do `INSERT` de um movimento com a mesma quantidade, na mesma transação e pelo mesmo método. Nenhum outro código escreve em `peca.saldo`.
- `ENTRADA`: reposição. A peça nasce com saldo 0. O estoque inicial é uma `ENTRADA` registrada na mesma transação do cadastro.
- `SAIDA_OS`: o técnico registra o consumo real de uma peça na OS, só em `EM_REPARO`.
- `DEVOLUCAO_OS`: corrige um lançamento ou devolve a peça ao estoque, em qualquer estado não final, limitada ao consumo líquido daquela peça na OS.
- `AJUSTE`: correção de inventário, com observação obrigatória.
- Ao cancelar, ou concluir sem conserto, as peças consumidas são listadas e o usuário escolhe quais voltam ao estoque. As devoluções e a transição acontecem na mesma transação.

### Indicadores (fase 3)

Só com o que os dados permitem: OS abertas por status, OS concluídas por mês, tempo médio entre recebimento e `AGUARDANDO_RETIRADA` (do histórico), taxa de aprovação de orçamentos, **valor de orçamentos aprovados** por mês (não é faturamento: não existe módulo de pagamentos), taxa de retorno em garantia e peças mais usadas (`SAIDA_OS` menos `DEVOLUCAO_OS`).

---

## 5. Segurança

- O `empresa_id` vem sempre do usuário da sessão, nunca da requisição. Toda consulta filtra por ele, e um recurso de outra empresa responde **404**.
- FKs compostas impedem, no banco, referências entre empresas diferentes.
- Sessão com cookie `HttpOnly`, `Secure` e `SameSite`, CSRF ativo nos endpoints internos. Os endpoints públicos (token na URL, sem cookie) ficam fora do CSRF.
- A sessão guarda `usuario_id` e `versao_sessao`. Um filtro recarrega o usuário a cada requisição; se estiver inativo ou com `versao_sessao` diferente, a sessão é invalidada e a resposta é 401. Papel e empresa vêm sempre desse carregamento.
- Trocar a senha, redefini-la (pelo dono) ou desativar o usuário incrementa `versao_sessao`. Na troca da própria senha, a sessão atual recebe a nova versão e um novo id.
- Com `deve_trocar_senha`, só o endpoint de troca de senha é permitido.
- Senhas com bcrypt.

---

## 6. Regras transacionais

1. Um caso de uso é uma transação (`@Transactional` no service), em `READ COMMITTED`.
2. **Locks explícitos só nesta ordem:** `empresa` (pelo `UPDATE` do contador, ou por `SELECT ... FOR NO KEY UPDATE`, que toma o mesmo lock) → `ordem_servico` → `peca` (em ordem crescente de id). Nunca `SELECT ... FOR UPDATE` em `empresa`, `usuario`, `cliente` ou `equipamento`, nem alteração de colunas de PK ou `UNIQUE` delas. Os locks `FOR KEY SHARE` que as FKs tomam nas linhas referenciadas são compatíveis com os `UPDATE` comuns e não formam ciclos.
3. **Toda alteração de uma OS ou de suas linhas dependentes** (orçamento, itens, link, histórico, movimentos) começa com o lock pessimista da OS (`PESSIMISTIC_WRITE`), filtrado por `empresa_id`. Ações internas comparam a `versao` que a tela mostrou com a do banco; se diferir, 409.
4. **A `versao` da OS só é incrementada quando há alteração efetiva.** Se a própria OS mudou, o Hibernate incrementa. Se só as linhas dependentes mudaram, o lock é promovido para `PESSIMISTIC_FORCE_INCREMENT`, com a linha já travada. Caminhos idempotentes que não alteram nada retornam sem incrementar. Operações rejeitadas não incrementam, porque o rollback desfaz tudo.
5. **Criar OS:** contador da empresa, depois a OS, depois o histórico.
6. **Criar rascunho:** com a OS travada, nos estados permitidos, `numero_versao = max + 1`.
7. **Enviar versão:** com a OS travada, primeiro `substituido_em` na versão vigente, depois `ENVIADO` no rascunho, depois a OS e o histórico. A ordem importa: os índices únicos são verificados a cada linha alterada.
8. **Decidir versão:** travar a OS; no link, revalidar o token depois do lock; ler a versão pedida (precisa pertencer à OS). Se ela já tem a mesma decisão e não foi substituída, sucesso sem alteração. Se não está `ENVIADO`, 409. Se a OS não está `AGUARDANDO_APROVACAO`, 409. Senão, `UPDATE` condicional (`... AND status = 'ENVIADO'`), transição da OS e histórico.
9. **Link:** gerar, revogar e decidir com a OS travada. Gerar revoga o anterior antes de inserir o novo.
10. **Estoque:** só `UPDATE` relativo e condicional, mais o movimento, na mesma transação. Consumo e devolução travam a OS antes da peça. `ENTRADA` e `AJUSTE` travam só a peça. Nunca ler o saldo e gravar a partir do Java.
11. **Cancelar ou concluir com devoluções:** OS, depois as peças em ordem crescente, depois os movimentos, depois o status. Tudo ou nada.
12. **Garantia:** calculada uma vez, na entrega, e gravada.
13. **Último dono:** a empresa tem sempre pelo menos um `DONO` ativo. Desativar e rebaixar travam a empresa antes de contar os donos ativos, para que duas alterações simultâneas não removam os dois últimos.

---

## 7. Testes de integração previstos

Todos com Testcontainers e PostgreSQL real. Os de concorrência usam várias threads com transações reais.

**Isolamento e autorização**
- Para cada endpoint, um usuário da empresa B que acessa ou altera recurso da empresa A recebe 404.
- O banco rejeita referência cruzada entre empresas nas FKs de negócio e nas de usuário (inserção direta via JDBC).
- `FUNCIONARIO` não cancela OS nem gerencia usuários.
- A empresa nunca fica sem `DONO` ativo, nem com dois donos se desativando ao mesmo tempo.

**Sessão**
- Usuário desativado recebe 401 com a sessão antiga.
- Troca de senha derruba as outras sessões e mantém a atual; redefinição pelo dono derruba as do funcionário.
- Mudança de papel vale na requisição seguinte.
- `deve_trocar_senha` bloqueia os outros endpoints.
- Endpoints públicos funcionam sem token CSRF; os internos exigem.

**Integridade no banco**
- Para cada `CHECK`, uma inserção inválida via JDBC é rejeitada pela constraint esperada, inclusive os casos com `NULL`.
- `UPDATE` e `DELETE` em `historico_os` e `movimento_estoque` são rejeitados.

**Máquina de estados**
- Unitário: todos os pares (de, para).
- Integração: fluxo completo e cada efeito colateral.
- `versao` desatualizada recebe 409; operação idempotente não incrementa a `versao`; mudança só em linhas dependentes incrementa.

**Numeração**
- N criações simultâneas na mesma empresa geram 1..N, sem repetição e sem buraco; falha no meio não consome número; empresas numeram de forma independente.
- Criar OS em paralelo com outras inserções da mesma empresa não causa bloqueio indevido nem deadlock.

**Orçamento**
- Só o rascunho é editável.
- Duas aprovações simultâneas da mesma versão: uma aplica, a outra responde sucesso idempotente.
- Duplo clique na aprovação depois de a OS ir para `EM_REPARO`: sucesso idempotente.
- Aprovação e recusa simultâneas: uma vence, a outra recebe 409.
- Aprovação pelo link simultânea com cancelamento: estado final coerente.
- Decidir versão substituída, ou versão `ENVIADO` de OS cancelada: 409.
- Versão substituída preserva status, `decidido_em` e canal.

**Link público**
- Token inválido, expirado ou revogado: mesma resposta 404.
- O banco não contém o token em claro.
- Novo link revoga o anterior; entrega e cancelamento revogam.
- A resposta pública não contém dados pessoais.
- Revogação simultânea com decisão: a decisão é rejeitada se a revogação vier antes.

**Estoque**
- Duas OS consumindo a última unidade ao mesmo tempo: uma consegue, a outra recebe 409, saldo 0 e um único movimento.
- Devolução acima do consumo líquido é rejeitada; nenhum movimento em OS final.
- Cancelamento com devoluções é atômico.
- Dois cancelamentos que devolvem as mesmas peças em ordens opostas terminam sem deadlock.
- Peça com quantidade inicial: saldo e `ENTRADA` coerentes; falha desfaz os dois.
- Reconciliação: saldo igual à soma dos movimentos em todos os cenários.

**Garantia**
- A entrega de OS reparada grava `garantia_dias` e `garantia_ate` coerentes.
- Entrega às 23h30 no fuso da empresa usa aquele dia, mesmo já sendo o dia seguinte em UTC.
- Mudar o padrão da empresa não altera OS antigas.
- O banco rejeita OS entregue e reparada sem `garantia_ate`, e OS não reparada com `garantia_ate`.
- Fuso inválido, offset fixo ou zona `Etc/` são rejeitados no cadastro.
