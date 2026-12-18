# FixFlow

Sistema de gestão de ordens de serviço para pequenas assistências técnicas de celulares e eletrônicos: recebimento do aparelho, diagnóstico, orçamento com aprovação, reparo, entrega e garantia.

É um projeto de portfólio e aprendizado, construído com regras de negócio realistas e cuidado com isolamento entre empresas, integridade dos dados e concorrência.

## Stack

- **Backend:** Java 25, Spring Boot 4.2, Spring Data JPA, Flyway
- **Banco:** PostgreSQL 18
- **Testes:** JUnit 5 e Testcontainers (PostgreSQL real, sem mocks de banco)
- **Frontend:** React, Vite e Tailwind (a partir da entrega 4)

## Documentação

- [Modelagem](docs/modelagem.md): estados da OS, tabelas, regras de negócio, concorrência e testes previstos
- [Decisões de arquitetura (ADRs)](docs/adr/)

## Estrutura

```
backend/        API Spring Boot
docs/           modelagem e ADRs
compose.yaml    PostgreSQL para desenvolvimento local
```

## Pré-requisitos

- **JDK 25 ou mais novo.** O alvo do projeto é o Java 25 (`java.version` no `pom.xml`), e o CI usa exatamente o 25. Com um JDK mais novo, o código continua restrito à linguagem e às APIs do 25. Para paridade total com o CI, aponte o `JAVA_HOME` para um JDK 25.
- **Docker em execução.** Os testes de integração usam o Testcontainers, que sobe um PostgreSQL próprio a cada execução.

Não é preciso instalar Maven: o projeto traz o Maven Wrapper.

## Rodar os testes

Os testes **não** dependem do `docker compose`: basta o Docker estar em execução.

Windows (PowerShell):

```powershell
cd backend
.\mvnw.cmd verify
```

Linux e macOS (o mesmo comando usado no CI):

```bash
cd backend
./mvnw verify
```

## Rodar a aplicação localmente

O `compose.yaml` sobe um PostgreSQL com dados persistentes, na porta **5433** (para não disputar a 5432 com um PostgreSQL instalado na máquina).

Windows (PowerShell):

```powershell
docker compose up -d
cd backend
.\mvnw.cmd spring-boot:run
```

Linux e macOS:

```bash
docker compose up -d
cd backend
./mvnw spring-boot:run
```

As credenciais do `compose.yaml` e os valores padrão do `application.yml` servem só ao ambiente local. Em outros ambientes, a conexão é configurada pelas variáveis `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`.

Para parar o banco: `docker compose down` (os dados ficam no volume `postgres-data`; `docker compose down -v` apaga tudo).
