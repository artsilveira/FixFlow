# ADR 0002: Multi-tenancy por coluna empresa_id com FKs compostas

- **Status:** aceito
- **Data:** 17/12/2026

## Contexto

Várias assistências usam o mesmo sistema. Uma empresa acessar dados de outra é o pior defeito possível num SaaS, e precisa ser impedido mesmo na presença de bugs.

## Decisão

Banco único, schema único, coluna `empresa_id` em toda tabela de negócio, com quatro camadas de proteção:

1. **Origem do tenant:** o `empresa_id` vem sempre do usuário autenticado, recarregado do banco a cada requisição. Nunca de parâmetro, corpo ou cabeçalho.
2. **Consultas:** todo método de repositório recebe o `empresa_id` (`findByIdAndEmpresaId`). Recurso de outra empresa responde **404**, e não 403, para não confirmar que o id existe.
3. **FKs compostas no banco:** cada tabela referenciada tem `UNIQUE (id, empresa_id)` e as referências são `FOREIGN KEY (x_id, empresa_id) REFERENCES x (id, empresa_id)`, inclusive as que apontam para `usuario`. Mesmo que o Java tente ligar dados de empresas diferentes, o PostgreSQL recusa.
4. **Testes:** para cada endpoint, um teste em que um usuário da empresa B tenta ler ou alterar um recurso da empresa A e recebe 404.

`empresa_id` é `NOT NULL` em todas as tabelas, inclusive nas filhas (itens, histórico). Isso é obrigatório: uma FK composta com coluna nula não é verificada (`MATCH SIMPLE`), e um `empresa_id` nulo desligaria a proteção em silêncio. A regra única ("toda tabela tem") também é mais fácil de auditar do que uma lista de exceções.

As PKs são `bigint` sequenciais. O isolamento não depende de o id ser imprevisível; o único identificador que precisa ser secreto é o token do link público, que é separado.

## Alternativas descartadas

- **Schema ou banco por empresa:** isolamento mais forte, mas migrations multiplicadas e operação complexa para a escala do projeto.
- **Row Level Security do PostgreSQL ou `@TenantId` do Hibernate desde o início:** reforços possíveis no futuro. O filtro explícito deixa claro o que acontece em cada consulta, e as FKs compostas já impedem a corrupção cruzada.

## Consequências

- Toda consulta e todo teste de endpoint precisam considerar a empresa.
- O banco garante a coerência entre empresas nas referências; a aplicação garante o filtro nas leituras.
