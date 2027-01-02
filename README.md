# 👨🏽‍💻 Voy Registration 👤

Este projeto trata-se de uma API Rest para realizar o cadastro de Usuários.

[![GitHub stars](https://img.shields.io/github/stars/VoyOfficial/ms-registration-spring-boot?color=7159)](https://github.com/VoyOfficial/ms-registration-spring-boot/stargazers)
![Maven Central with version prefix filter](https://img.shields.io/maven-central/v/org.apache.maven/apache-maven/3.8.1?color=7159)

## 🤔 O que é este projeto?

Ele é uma aplicação responsável pelo domínio de Usuários do Projeto Voy, logo, essa API disponibiliza uma série de
endpoints
para realizar o CRUD de Usuário.

## � Diretrizes de Desenvolvimento

Este projeto segue rigorosas práticas de engenharia de software:

- **🏛️ Clean Architecture**: Arquitetura em camadas (Domain, Application, Infrastructure)
- **✨ Clean Code**: Princípios de código limpo por Uncle Bob
- **🔄 Testes obrigatórios**: unidade e integração antes de concluir a mudança (sem TDD dentro do loop do agente)
- **💎 Atomic Commits**: Commits atômicos por Martin Fowler

**📖 Documentação completa**: [.github/DEVELOPMENT_GUIDELINES.md](.github/DEVELOPMENT_GUIDELINES.md)

**🤖 Instruções GitHub Copilot**: [.github/copilot-instructions.md](.github/copilot-instructions.md)

### Quick Start para Desenvolvedores

Antes de começar a desenvolver, leia:
1. [Estrutura da Clean Architecture](.github/docs/ARCHITECTURE.md)
2. [Princípios Clean Code](.github/docs/CODE_CONVENTIONS.md)
3. [Workflow de testes](.cursor/rules/testing-workflow.mdc)
4. [Padrão de Commits](.github/docs/COMMITS.md)

## �🚀 Executando a aplicação 👾

### 📍 Local

Se você quiser fazer alguma modificação no código precisará ter instalado em sua máquina as seguintes ferramentas:

- [Java JDK 11+](https://www.oracle.com/br/java/technologies/javase-jdk11-downloads.html)
- [Maven 3.8.1](https://maven.apache.org/download.cgi)

### 🐳 Docker

Este projeto conta com um **Dockerfile**, com as instruções para realizar o build da aplicação e subir o banco de dados,
ao realizar a subida de dados, um banco chamado **voy** será criado, os schemas serão criadas automaticamente utilizando os 
scripts localizados no caminho /src/main/resources/db.

Os requisitos para isso são:

- [Docker](https://www.docker.com/products/docker-desktop) - Baixe de acordo com o seu SO
- [Docker-compose](https://docs.docker.com/compose/install/) - Se estiver utilizando Windows, o Docker desktop já possui
  o docker-compose instalado

## ☁️ Deploy remoto (mobile / QA)

Para publicar uma instância alcançável pelo app (`voy-app-react-native`), use o
blueprint Render ou o tunnel efêmero. Guia completo: [docs/remote-deploy.md](docs/remote-deploy.md).

## 🎲 Executando a API com o docker-compose

Com esse repositório já clonado em sua máquina e com todos os pré-requisitos atendidos.

1. Você deve ir até a raiz do projeto onde o arquivo **docker-compose.yml** está.
2. Deve abrir um terminal na raiz do projeto.
3. Agora certifique-se que o seu Docker já está em execução.
4. Execute o seguinte comando no terminal:

```bash
docker-compose up -d
```

5. Com isso sua aplicação já está em execução por padrão na porta local 8080

## 🔧 Variáveis de Ambiente da Aplicação

| ENV_VARS             | Descrição                                                                                          |
|----------------------|----------------------------------------------------------------------------------------------------|
| API_PORT             | Porta que a aplicação utilizará em sua execução. (Default: 8080)                                   |
| ENABLE_MOCK_SERVICES | Flag para habilitar os mocks de integração com serviços externos (google places). (Default: false) |
| PLACES_API_KEY       | Chave de API do Google Places.                                                                     |
| REQUIRE_API_TOKEN    | Exige `Authorization: Bearer` em `/v1/**`. (Default: false; `true` no Render)                      |
| API_ACCESS_TOKEN     | Token compartilhado do serviço. Obrigatório quando `REQUIRE_API_TOKEN=true`.                       |
| DATABASE_HOST        | Host do banco de dados utilizado. (Default: localhost ; Postgres)                                  |
| DATABASE_PORT        | Porta do banco de dados utilizado. (Default: 5432 ; Postgres)                                      |
| DATABASE_DB          | Banco de dados utilizado dentro. (Default: voy)                                                    |
| DATABASE_USER        | Usuário do banco de dados. (Default: postgres)                                                     |
| DATABASE_PASSWORD    | Senha do banco de dados. (Default: password)                                                       |
| DATABASE_SCHEMA      | Esquema do banco de dados. (Default: registration)                                                 |
| IT_DATASOURCE_URL    | JDBC URL do Postgres das ITs de login (`voy_login_it`). Obrigatória para `./mvnw clean verify`. As provas V2 de lugares próximos reusam o host e trocam o banco para `voy_nearby_v2_it`. |
| IT_DATASOURCE_NO_ADMIN_URL | JDBC URL do Postgres da IT de bootstrap sem admin (`voy_login_noadmin`). Obrigatória.        |
| IT_DATASOURCE_USERNAME | Usuário do Postgres das ITs. Obrigatória.                                                       |
| IT_DATASOURCE_PASSWORD | Senha do Postgres das ITs. Obrigatória.                                                         |
| JWT_HMAC_SECRET      | Segredo HMAC-SHA256 do JWT de usuário. Obrigatório, com pelo menos 32 bytes. A aplicação não sobe se estiver vazio ou curto. |
| VOY_LOGIN_RATE_LIMIT_ENABLED | Liga o limite de falhas de `POST /v1/auth/login`. Default `true`. Com `false`, o login volta ao 401 genérico da #72. |
| VOY_LOGIN_RATE_LIMIT_EMAIL_MAX_FAILURES | Falhas por email na janela antes do lockout. Default `5`. |
| VOY_LOGIN_RATE_LIMIT_IP_MAX_FAILURES | Falhas por IP na janela antes do lockout. Default `20`. |
| VOY_LOGIN_RATE_LIMIT_WINDOW | Janela das falhas de login. Default `15m`. |
| VOY_LOGIN_RATE_LIMIT_LOCKOUT | Duração do bloqueio de login. Default `15m`. Estouro responde 429 com `Retry-After`. |
| VOY_SIGNUP_RATE_LIMIT_ENABLED | Liga o teto de `POST /v1/users` por IP. Default `true`. |
| VOY_SIGNUP_RATE_LIMIT_IP_MAX_ATTEMPTS | Tentativas de cadastro por IP (201 e 409) na janela. Default `10`. 422 não conta. |
| VOY_SIGNUP_RATE_LIMIT_WINDOW | Janela das tentativas de cadastro. Default `15m`. |
| VOY_SIGNUP_RATE_LIMIT_LOCKOUT | Duração do bloqueio de cadastro. Default `15m`. Estouro responde 429 com `Retry-After`. |
| ADMIN_EMAIL          | Email do admin criado no bootstrap da subida. Sem esta variável e `ADMIN_INITIAL_PASSWORD`, o bootstrap não cria admin. |
| ADMIN_INITIAL_PASSWORD | Senha inicial do admin do bootstrap. Gravada só como hash bcrypt. Sem ela e `ADMIN_EMAIL`, nada é criado. Precisa atender à política de senha forte; se falhar, o admin não é criado e um aviso é registrado sem o valor. |
| VOY_JOBS_ENABLED     | Liga o agendamento Spring `@Scheduled` dos 8 jobs em lote. Default `false`. Ligar só em produção.        |
| VOY_JOBS_CATCH_UP_ENABLED | Liga o catch-up do pipeline depois que o serviço acorda. Default `true`. |
| VOY_JOBS_CATCH_UP_MAX_AGE | Idade máxima do último pipeline `SUCCEEDED` antes de um novo catch-up. Default `20h`. |
| VOY_JOBS_LOCK_TTL | Tempo de vida do lock de jobs. Default `45m`. Lock expirado solta corrida `RUNNING` órfã. |
| VOY_OPENDATA_LIVE_ENABLED | Liga OSM Overpass quando `VOY_OPENDATA_OSM_URI` está vazio. Default `true`. |
| VOY_OPENDATA_MAX_BYTES | Teto de bytes por download de dados abertos. Default `33554432`. |
| VOY_OPENDATA_MAX_TILES | Teto de tiles Overpass por destino. Default `48`, o bastante para o bbox de São Paulo com folga. Acima do teto o job ingere os tiles lidos e grava erro parcial. |
| VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX | Teto global de destinos `osm-*` novos em 24 h. Default `20`. Sem `X-User-Token` o discover não cria destino. |
| VOY_OPENDATA_OVERPASS_URL | URL do Overpass. Default `https://overpass-api.de/api/interpreter`. |
| VOY_OPENDATA_ALLOWED_HOSTS | Hosts permitidos para URI HTTPS de arquivo. O host do Overpass entra sozinho no modo live. |
| VOY_OPENDATA_OSM_URI | Extrato OSM. Vazio + live usa Overpass no bbox de cada destino. |
| VOY_OPENDATA_FSQ_OS_URI | Extrato FSQ OS com latitude/longitude. Vazio não baixa o Parquet nacional. |
| VOY_OPENDATA_CADASTUR_URI | Extrato Cadastur com latitude/longitude. O dump oficial do Ministério não traz coordenada e não é baixado. |
| VOY_JOBS_OPEN_DATA_SYNC_CRON | Cron do `OpenDataSyncJob`. Default `0 0 3 * * *`.                                          |
| VOY_JOBS_CADASTUR_SYNC_CRON | Cron do `CadasturSyncJob`. Default `0 30 3 * * *`.                                           |
| VOY_JOBS_ENTITY_RESOLUTION_CRON | Cron do `EntityResolutionJob`. Default `0 0 4 * * *`.                                     |
| VOY_JOBS_DESTINATION_BACKFILL_CRON | Cron do `DestinationBackfillJob`. Default `0 30 4 * * *`.                              |
| VOY_JOBS_TOURIST_HOTSPOT_CRON | Cron do `TouristHotspotDerivationJob`. Default `0 45 4 * * *`.                               |
| VOY_JOBS_LOCAL_SCORE_CRON | Cron do `LocalScoreRecomputeJob`. Default `0 0 5 * * *`.                                      |
| VOY_JOBS_COVERAGE_REPORT_CRON | Cron do `CoverageReportJob`. Default `0 30 5 * * *`.                                      |
| VOY_JOBS_GOOGLE_REVALIDATION_CRON | Cron mensal do `GoogleRevalidationJob`. Default `0 0 2 1 * *`.                         |
| VOY_PLACES_DISCOVER_SNAPSHOT_MAX | Teto de snapshots de discover retidos. Default `200`. No teto, a próxima página falha com 503 em vez de truncar. |
| TRIPADVISOR_API_KEY | Chave da Tripadvisor Terra API, enviada no header `X-API-Key`. Sem valor, o fallback segue sem nota. |
| TRIPADVISOR_BASE_URL | Base da Terra API. Default `https://terra.tripadvisor.com/api`. |

O IP do cliente vem de `CF-Connecting-IP` quando o valor é um literal IPv4 ou IPv6; senão usa `getRemoteAddr()`. A origem só pode ser alcançada pela borda Cloudflare/Render, porque esse cabeçalho é confiado.

## Política de senha forte

`POST /v1/users`, `POST /v1/admin/curators` e `ADMIN_INITIAL_PASSWORD` exigem:

- mínimo de 8 caracteres
- máximo de 72 bytes (limite do bcrypt)
- pelo menos 1 letra maiúscula
- pelo menos 1 letra minúscula
- pelo menos 1 número
- pelo menos 1 caractere especial

A API responde 422 e informa qual regra falhou. O login não reaplica a regra, para contas já existentes.

## Jobs e dados abertos

`POST /v1/admin/jobs/{jobName}/run` dispara um job ou `pipeline` e responde 202. `GET /v1/admin/jobs` lista a última corrida. Os dois exigem admin em `X-User-Token`. Cadastur e FSQ OS só entram na base com URI de extrato com coordenada.

## 📝Fazendo requisições - Insomnia

Essa aplicação tem um workspace com todas as requisições disponíveis configurado no aplicativo **Insomnia**, clicando no
botão abaixo você pode
baixar o workspace de requests utilizados nesse projeto.

[![Run in Insomnia}](https://insomnia.rest/images/run.svg)](https://insomnia.rest/run/?label=Voy&uri=https%3A%2F%2Fgist.githubusercontent.com%2Fmatheuscarv69%2F2acaa18a9e235c0e6ae21c49985aa138%2Fraw%2Fdb1a225839db36c04d827d8e550cd1f523932f2d%2FCollection)

Além disso a mesma foi documentada usando o Swagger, por meio dele você também pode ter acesso as requisições e aos
modelos de dados recebidos e enviados pela aplicação.
Com a aplicação sendo executada, você pode acessar a página do Swagger por meio da url abaixo.

```bash
http://localhost:8080/api/registration/swagger-ui/index.html#/
```

## 📝Spring Actuator

Esse projeto conta com o Spring Actuator implementado, isso possibilita verificar informações dele durante sua execução,
tais como saúde, env vars e muito mais.

Essas informações podem ser acessadas por meio do seguinte endpoint:

```
http://localhost:2022/actuator/portal-admin
```

## 🚀 Tecnologias 👩‍🚀

As seguintes tecnologias foram utilizadas no desenvolvimento do projeto.

- Java 11
- Spring Boot 2.7.5
    - Web
    - Validation
    - Devtools
    - Data JPA
    - Postgres
    - Profiles
- Hibernate-types-52
- H2-Database
- Lombok
- OpenAPI

- [Spring Boot Admin](https://codecentric.github.io/spring-boot-admin/current/)

## 👨🏻‍💻 Autor

<br>
<a href="https://github.com/matheuscarv69">
 <img style="border-radius: 35%;" src="https://avatars1.githubusercontent.com/u/55814214?s=460&u=ffb1e928527a55f53df6e0d323c2fd7ba92fe0c3&v=4" width="100px;" alt=""/>
 <br />
 <sub><b>Matheus Carvalho</b></sub></a> <a href="https://github.com/matheuscarv69" title="Matheus Carvalho">🚀</a>

Feito por Matheus Carvalho, entre em contato!✌🏻

 <p align="left">
    <a href="mailto:matheus9126@gmail.com" alt="Gmail" target="_blank">
      <img src="https://img.shields.io/badge/Gmail-D14836?style=for-the-badge&logo=gmail&logoColor=white&link=mailto:matheus9126@gmail.com"/></a>
    <a href="https://www.linkedin.com/in/matheus-carvalho69/" alt="Linkedin" target="_blank">
        <img src="https://img.shields.io/badge/LinkedIn-0077B5?style=for-the-badge&logo=linkedin&logoColor=white&link=https://www.linkedin.com/in/matheus-carvalho69/"/></a>  
    <a href="https://www.instagram.com/_mmcarvalho/" alt="Instagram" target="_blank">
      <img src="https://img.shields.io/badge/Instagram-E4405F?style=for-the-badge&logo=instagram&logoColor=white&link=https://www.instagram.com/_mmcarvalho/"/></a>  
  </p>
