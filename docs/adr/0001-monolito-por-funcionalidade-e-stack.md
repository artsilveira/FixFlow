# ADR 0001: Monólito organizado por funcionalidade e stack

- **Status:** aceito
- **Data:** 17/12/2026

## Contexto

O FixFlow é um projeto de portfólio e aprendizado, desenvolvido por uma pessoa, com regras de negócio realistas. Precisa demonstrar engenharia de software sem complexidade que o tamanho do sistema não justifica.

## Decisão

- **Um monólito** Spring Boot, com o código organizado **por funcionalidade** (`cliente`, `ordemservico`, `orcamento`...) e não por camada técnica. Cada pacote tem seu controller, service, repository, entidades e DTOs. Pacotes são criados quando a funcionalidade é implementada.
- **Java 25** (LTS) como alvo, via `java.version` no `pom.xml`, que vira a opção `release` do compilador. O CI usa exatamente o JDK 25; localmente, um JDK mais novo é aceito, porque o `release` impede o uso de linguagem e APIs posteriores ao 25.
- **Spring Boot 4.2.0**, com versão exata no `pom.xml`. **Maven** com Maven Wrapper.
- **PostgreSQL 18**, com o schema controlado pelo **Flyway**. O Hibernate só valida o mapeamento (`ddl-auto: validate`).
- **Testcontainers** para os testes de integração, sempre contra um PostgreSQL real.
- DTOs como `record`, entidades com métodos de domínio em vez de setters, mapeamento manual. **Sem Lombok e sem MapStruct.**
- Domínio em português (tabelas, colunas e classes como `OrdemServico`), termos do framework em inglês (`Repository`, `Controller`).
- Frontend em React com Vite e Tailwind, no mesmo repositório (`frontend/`), servido no mesmo domínio da API.

## Alternativas descartadas

- **Microsserviços, arquitetura hexagonal, CQRS, mensageria:** resolvem problemas de escala e de times grandes que não existem aqui, e multiplicariam o código de infraestrutura.
- **Uma interface para cada service:** não há segunda implementação nem necessidade de substituição.
- **Gradle:** mais rápido, mas exige aprender uma DSL que não acrescenta ao objetivo do projeto.
- **Maven Toolchains ou Enforcer para fixar o JDK:** acrescentam configuração por máquina sem proteger nada além do que o `release` e o CI já protegem.
- **Next.js:** não há SEO nem renderização no servidor a resolver.

## Consequências

- Uma única aplicação para rodar, testar e implantar.
- Regras de uma funcionalidade ficam juntas, fáceis de encontrar.
- Se um módulo um dia precisar ser separado, a organização por funcionalidade já delimita as fronteiras.
