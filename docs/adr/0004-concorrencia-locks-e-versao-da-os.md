# ADR 0004: Concorrência: ordem de locks e versão da OS

- **Status:** aceito
- **Data:** 17/12/2026

## Contexto

Vários funcionários e o cliente (pelo link) podem agir sobre a mesma OS ao mesmo tempo. Duas OS podem disputar a última unidade de uma peça. A numeração das OS não pode repetir nem ter buracos. Tudo isso precisa ser correto sem mecanismos distribuídos.

## Decisão

**Nível de isolamento:** `READ COMMITTED` (padrão). Os pontos críticos usam locks de linha e gravações condicionais, não leituras seguidas de escrita.

**Ordem global de locks explícitos:**

1. `empresa`, apenas pelo `UPDATE ... RETURNING` do contador de OS;
2. `ordem_servico`, com lock pessimista;
3. `peca`, por `UPDATE` relativo, em ordem crescente de id.

Nunca `SELECT ... FOR UPDATE` em `empresa`, `usuario`, `cliente` ou `equipamento`, nem alteração de colunas de PK ou `UNIQUE` delas. Assim, os locks `FOR KEY SHARE` que o PostgreSQL toma nas linhas referenciadas por FKs são sempre compatíveis com os `UPDATE` comuns (`FOR NO KEY UPDATE`) e não formam ciclos.

**Lock da OS:** toda operação que altera a OS ou suas linhas dependentes começa com `PESSIMISTIC_WRITE` na OS, filtrado por `empresa_id`. Isso serializa as operações da mesma OS: cada uma enxerga o que a anterior gravou.

**Versão da OS (lock otimista):** protege contra decisões tomadas sobre uma tela desatualizada. Ações internas enviam a `versao` que a tela mostrou; depois do lock, se diferir da do banco, 409. A versão **só é incrementada quando há alteração efetiva**:
- se a própria OS mudou, o Hibernate incrementa;
- se só as linhas dependentes mudaram, o lock é promovido para `PESSIMISTIC_FORCE_INCREMENT`, com a linha já travada;
- caminhos idempotentes sem alteração retornam sem incrementar;
- operações rejeitadas não incrementam, porque o rollback desfaz tudo.

**Ordem dentro da transação:** os índices únicos são verificados a cada linha alterada. Por isso, ao enviar uma nova versão de orçamento, primeiro se encerra a vigente e depois se ativa a nova; ao gerar um link, primeiro se revoga o anterior e depois se insere o novo.

**Estoque:** o saldo só muda por `UPDATE peca SET saldo = saldo + :q WHERE ... AND saldo + :q >= 0`, seguido do movimento, na mesma transação e por um único método. Ler o saldo no Java e gravar o valor calculado é proibido: entre a leitura e a escrita outra transação pode gravar, e uma baixa se perderia sem que nenhuma constraint percebesse.

## Alternativas descartadas

- **`SERIALIZABLE`:** exigiria tratar falhas de serialização e repetir transações em todo o sistema, para proteger pontos que os locks de linha já protegem.
- **Sequence do PostgreSQL por empresa para a numeração:** gera buracos em rollback e um objeto de banco por tenant.
- **`MAX(numero) + 1`:** repete números sob concorrência.
- **Locks distribuídos (Redis):** sem necessidade com um único banco.

## Consequências

- Operações da mesma OS acontecem em fila; OS diferentes não se afetam.
- Toda operação nova sobre uma OS precisa seguir o mesmo roteiro: lock, verificação da versão, alteração, incremento só se houve mudança.
- Os cenários de concorrência têm testes de integração com várias threads e transações reais.
