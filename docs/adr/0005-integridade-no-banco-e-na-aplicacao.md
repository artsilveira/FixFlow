# ADR 0005: Integridade: o que fica no banco e o que fica na aplicação

- **Status:** aceito
- **Data:** 17/12/2026

## Contexto

Regras de negócio podem ser garantidas pelo PostgreSQL (constraints e triggers) ou pelo Java. Garantir no banco protege contra qualquer bug da aplicação; garantir no Java mantém a regra visível e testável junto do código que a usa. É preciso um critério.

## Decisão

**No banco, com `CHECK`, `UNIQUE` e FKs:** tudo o que pode ser expresso sobre uma única linha ou por unicidade.
- Invariantes de estado da OS e do orçamento (que campos são obrigatórios ou proibidos em cada estado).
- Saldo de estoque nunca negativo e coerência entre tipo e sinal do movimento.
- Unicidades: número da OS por empresa, versão do orçamento por OS, um orçamento em aberto e um aprovado vigente por OS (índices parciais), um link ativo por OS, e-mail.
- Coerência entre empresas pelas FKs compostas ([ADR 0002](0002-multi-tenancy-por-empresa.md)).

**Regras para escrever `CHECK`:** um `CHECK` só rejeita quando a expressão é `FALSE`; se for `NULL`, a linha passa. Por isso:
- colunas anuláveis aparecem só como `IS NULL`, `IS NOT NULL` ou `IS [NOT] DISTINCT FROM`;
- texto obrigatório é `x IS NOT NULL AND btrim(x) <> ''`;
- todo `CASE` termina com `ELSE false`;
- enums obrigatórios são `NOT NULL`;
- "se e somente se" é escrito como `(A) = (B)`, que nunca resulta em `NULL`.

**No banco, com trigger:** apenas a imutabilidade de `historico_os` e `movimento_estoque` (rejeitar `UPDATE` e `DELETE`), junto com essas entidades marcadas como imutáveis no Hibernate. O trigger não carrega regra de negócio: é uma trava com um único comportamento.

**Na aplicação, com testes:** regras que cruzam tabelas ou dependem de dados externos. Validade das transições, orçamento aprovado exigido em `EM_REPARO`, congelamento dos itens enviados, campos imutáveis, fórmula da garantia, limite de devolução de peças, regras da OS de garantia e validação do fuso horário. A lista completa está em [modelagem.md](../modelagem.md#o-que-fica-na-aplicação-de-propósito).

**Constraints nomeadas** (`<tabela>_<regra>_ck`, `_uk`). Os testes de banco inserem dados inválidos direto via JDBC e conferem que a recusa veio da constraint esperada, e não de outra.

## Alternativas descartadas

- **Triggers para regras entre tabelas** (como manter o saldo a partir dos movimentos, ou validar transições): esconderiam regras de negócio longe do código e dos testes que as explicam.
- **Usuários de banco separados** para migrations e aplicação, com permissões restritas sobre as tabelas de histórico: a solução mais rigorosa para a imutabilidade, mas exige dois usuários em todos os ambientes. A proteção pretendida é contra bugs da aplicação, e o trigger basta.
- **Tipo `ENUM` do PostgreSQL:** alterar seus valores em migrations é mais trabalhoso do que trocar um `CHECK`.

## Consequências

- Estados inconsistentes não podem ser gravados, mesmo com um bug no Java.
- Cada `CHECK` tem um teste de integração que tenta violá-lo, inclusive com valores nulos.
- Uma regra nova exige decidir, por este critério, onde ela mora.
