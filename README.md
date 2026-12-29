# 🛡️ FleetRisk

[![CI/CD](https://github.com/RuanPablo2/Fleet-Risk/actions/workflows/deploy.yml/badge.svg?branch=main)](https://github.com/RuanPablo2/Fleet-Risk/actions/workflows/deploy.yml)
![Java](https://img.shields.io/badge/Java-21-blue?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4-brightgreen?logo=springboot)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3-FF6600?logo=rabbitmq)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?logo=redis)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker)

Sistema de cotação de seguros para frotas comerciais. O corretor monta a frota, escolhe as coberturas de cada veículo, recebe o prêmio calculado em tempo real e gera a proposta em PDF, enviada por e-mail.

Por trás disso há **7 microsserviços Spring Boot** que se comunicam por eventos no RabbitMQ, atrás de um API Gateway, rodando em uma instância ARM da Oracle Cloud.

## 🚀 Teste agora

| | |
| --- | --- |
| **Aplicação** | https://fleetrisk.vercel.app |
| **Swagger** | https://fleetrisk-ruanpablo2.duckdns.org/swagger-ui/index.html |
| **Código do front-end** | [fleet-risk-web](https://github.com/RuanPablo2/fleet-risk-web) (Angular 19) |

**Conta de demonstração:** `demo@fleetrisk.com` / `demo@1234`

Pode criar, calcular e aprovar cotações à vontade: um job restaura os dados da conta todos os dias, à meia-noite e ao meio-dia. Para testar uma conta própria, basta se cadastrar.

## 🖼️ Telas

| Dashboard | Busca de veículos na FIPE |
| --- | --- |
| ![Dashboard com os totais por status e a lista de cotações](docs/screenshots/dashboard.png) | ![Busca de modelos com autocomplete e escolha das coberturas](docs/screenshots/busca-de-veiculos.png) |
| **Cotação aprovada** | **Proposta em PDF** |
| ![Cotação aprovada com o prêmio de cada veículo e o total da frota](docs/screenshots/cotacao-aprovada.png) | ![Proposta em PDF com o resumo da frota e as coberturas](docs/screenshots/proposta-pdf.png) |

## 📐 Arquitetura

```mermaid
flowchart TB
    web["Front-end Angular"] -->|HTTPS e WebSocket| gateway["fleet-gateway<br/>JWT e roteamento"]

    gateway --> auth["auth-service<br/>PostgreSQL"]
    gateway --> quote["quote-service<br/>PostgreSQL"]
    gateway --> vehicle["vehicle-service<br/>PostgreSQL e Redis"]
    gateway --> document["document-service<br/>PDF"]

    quote -->|REST| vehicle
    vehicle --> fipe(["API da FIPE"])
    quote --> gemini(["API do Gemini"])

    quote <--> rabbit{{"RabbitMQ"}}
    document <--> rabbit
    rabbit <--> pricing["pricing-service<br/>cálculo do prêmio"]
    rabbit --> notification["notification-service<br/>e-mail"]
```

Para simplificar, o diagrama omite duas chamadas REST internas: o pricing-service consulta o valor FIPE no vehicle-service, e o notification-service busca o PDF no document-service.

| Módulo | Responsabilidade |
| --- | --- |
| `fleet-gateway` | Ponto de entrada: valida o JWT, roteia as chamadas e agrega o Swagger |
| `fleet-auth-service` | Cadastro e login de corretores, com BCrypt e emissão do JWT |
| `fleet-quote-service` | Ciclo de vida das cotações, isolamento entre corretores, WebSocket e mensagem com IA |
| `fleet-vehicle-service` | Catálogo local de veículos e consulta à FIPE com cache no Redis |
| `fleet-pricing-service` | Motor de cálculo, sem estado e acionado por eventos |
| `fleet-document-service` | Geração da proposta em PDF (Thymeleaf e OpenPDF) |
| `fleet-notification-service` | Envio da proposta por e-mail |
| `fleet-common` | Biblioteca com DTOs, exceções e tratamento de erros compartilhados |

### Da cotação ao PDF

```mermaid
sequenceDiagram
    actor C as Corretor
    participant Q as quote-service
    participant R as RabbitMQ
    participant P as pricing-service
    participant D as document-service
    participant N as notification-service

    C->>Q: POST /quotes/{id}/calculate
    Q-->>C: 202 Accepted
    Q->>R: quote.created.key
    R->>P: calcula o prêmio de cada cobertura
    P->>R: quote.calculated.key
    R->>Q: grava os prêmios
    Q-->>C: WebSocket: CALCULATED

    C->>Q: PATCH /quotes/{id}/approve
    Q->>R: quote.approved.key
    R->>D: gera o PDF
    D->>R: document.generated.key
    R->>N: prepara o e-mail
    N->>D: busca o PDF por HTTP
    N-->>C: e-mail com a proposta
```

## 🔥 Destaques técnicos

- **Cálculo assíncrono com retorno em tempo real:** a API responde na hora, o cálculo segue por eventos e o resultado chega à tela por WebSocket (STOMP sobre SockJS).
- **Isolamento entre corretores:** o dono de cada cotação é identificado pelo e-mail único extraído do JWT. O Gateway injeta a identidade no cabeçalho `X-Broker-Email` e descarta qualquer valor enviado pelo cliente.
- **Falha da FIPE não vira preço errado:** sem o valor do veículo, o rascunho pode ser salvo, mas o cálculo com cobertura Casco é recusado com `502`.
- **Mensagem comercial com IA:** o Gemini redige um texto de WhatsApp para o corretor enviar ao cliente. Se a API falhar, o sistema devolve uma mensagem padrão.
- **Demonstração que se restaura sozinha:** um job agendado recria a cada 12 horas uma cotação em cada etapa: rascunho, calculada e aprovada.
- **Deploy condicionado aos testes:** o GitHub Actions só atualiza a produção se os testes de todos os serviços passarem.

### Como o prêmio é calculado

As taxas são simplificadas, para fins de demonstração.

| Cobertura | Regra |
| --- | --- |
| Casco | 3% do valor FIPE ajustado pelo percentual contratado |
| RCF: danos materiais, corporais e morais | 0,5% do limite contratado, por cobertura |
| APP: morte e invalidez | 0,2% do limite contratado, por cobertura |
| Veículo anterior a 2020 | Acréscimo de R$ 500,00 |

Danos morais só podem ser contratados junto com danos materiais e corporais.

## 🔗 API

As rotas passam pelo Gateway e, exceto cadastro e login, exigem o cabeçalho `Authorization: Bearer <token>`. O contrato completo está no [Swagger](https://fleetrisk-ruanpablo2.duckdns.org/swagger-ui/index.html).

| Método | Rota | Descrição |
| --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Cadastra um corretor (pública) |
| `POST` | `/api/v1/auth/login` | Autentica e devolve o JWT (pública) |
| `GET` | `/api/v1/vehicles/models/search?query=` | Busca modelos no catálogo local |
| `GET` | `/api/v1/vehicles/{fipeCode}/years` | Lista os anos disponíveis do modelo |
| `GET` | `/api/v1/vehicles/{fipeCode}/years/{yearId}` | Consulta o valor na FIPE, com cache de 24 horas |
| `GET` | `/api/v1/quotes` | Lista as cotações, com paginação, busca e filtro por status |
| `GET` | `/api/v1/quotes/kpis` | Totais por status para o dashboard |
| `POST` | `/api/v1/quotes` | Cria uma cotação em rascunho |
| `GET` | `/api/v1/quotes/{id}` | Detalha a cotação, a frota e os prêmios |
| `PUT` | `/api/v1/quotes/{id}` | Atualiza a cotação, que volta a ser rascunho |
| `POST` | `/api/v1/quotes/{id}/calculate` | Salva as alterações e solicita o cálculo |
| `PATCH` | `/api/v1/quotes/{id}/approve` | Aprova a cotação calculada e dispara o PDF |
| `POST` | `/api/v1/quotes/{id}/resend-document` | Gera e envia a proposta novamente |
| `POST` | `/api/v1/quotes/{id}/broker-message` | Gera a mensagem de WhatsApp com IA |
| `GET` | `/api/v1/documents/quotes/{id}/download` | Baixa a proposta em PDF |

### Erros

As respostas de erro dos serviços seguem o formato `{ "code", "message", "timestamp" }`.

| Status | Códigos | Quando acontece |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Campo inválido ou JSON malformado |
| `401` | `AUTH_401` | Credenciais incorretas. Token ausente ou inválido é barrado pelo Gateway |
| `403` | `QUOTE_403`, `DOC_403` | Tentativa de acessar dados de outro corretor |
| `404` | `QUOTE_404`, `DOC_404`, `VEHICLE_404`, `YEAR_404` | Cotação, proposta ou veículo não encontrado |
| `422` | `QUOTE_422`, `AUTH_422`, `VEHICLE_422` | Regra de negócio violada, como aprovar um rascunho |
| `502` | `FIPE_502` | Tabela FIPE indisponível |

## 📨 Eventos

| Exchange | Routing key | Publica | Consome |
| --- | --- | --- | --- |
| `fleet.quote.events` | `quote.created.key` | quote | pricing |
| `fleet.quote.events` | `quote.calculated.key` | pricing | quote |
| `fleet.quote.events` | `quote.approved.key` | quote | document |
| `fleet.document.events` | `document.generated.key` | document | notification |

Quando o processamento falha, o consumidor tenta mais 3 vezes, com espera crescente. Se ainda assim falhar, a mensagem vai para a fila de erro do serviço, com o motivo registrado nos cabeçalhos, e não bloqueia as demais.

| Serviço | Fila de erro |
| --- | --- |
| pricing | `quote.created.queue.dlq` |
| quote | `quote.calculated.queue.dlq` |
| document | `fleet.document.generate.queue.dlq` |
| notification | `fleet.notification.email.queue.dlq` |

## ☁️ Infraestrutura

- **Oracle Cloud:** instância Ampere A1 (ARM64), com domínio no DuckDNS e HTTPS terminado no Nginx Proxy Manager.
- **Docker Compose:** serviços, bancos, fila e cache em uma rede interna. Banco, cache e broker não são publicados na internet.
- **Dados:** uma instância PostgreSQL com um banco separado para cada serviço que persiste dados.
- **CI/CD:** cada push na `main` executa os testes no GitHub Actions e, se passarem, compila e atualiza os contêineres no servidor.

## 💻 Como rodar localmente

**Pré-requisitos:** JDK 21 e Docker com Docker Compose.

**1. Clone o repositório**

```bash
git clone https://github.com/RuanPablo2/Fleet-Risk.git
cd Fleet-Risk
```

**2. Crie um arquivo `.env` na raiz**

```properties
DB_USER=postgres
DB_PASSWORD=sua_senha_db
RABBIT_USER=admin
RABBIT_PASSWORD=sua_senha_rabbit
REDIS_PASSWORD=sua_senha_redis
JWT_SECRET=uma_chave_aleatoria_com_pelo_menos_32_caracteres
HIBERNATE_DDL_AUTO=update
MAIL_USERNAME=seu_email@gmail.com
MAIL_PASSWORD=senha_de_app_do_google
GEMINI_API_KEY=sua_chave_do_gemini
```

Sem credenciais válidas de e-mail ou do Gemini o sistema funciona, mas não envia a proposta e usa a mensagem comercial padrão.

`GATEWAY_BIND_IP` é opcional e define em qual IP da máquina o Gateway atende. O padrão é `127.0.0.1`.

**3. Compile os serviços e suba os contêineres**

```bash
sh mvnw -Dmaven.test.skip=true package
docker compose -f docker-compose.prod.yml up -d --build
```

No Windows, troque `sh mvnw` por `.\mvnw.cmd`. Os bancos são criados automaticamente, e o primeiro início demora mais porque importa o catálogo de veículos.

| Serviço | Endereço |
| --- | --- |
| API Gateway | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| RabbitMQ Management | http://localhost:15672 |

**Testes**

```bash
sh mvnw test
```

Não dependem de banco, fila nem credenciais.

## 🗺️ Próximos passos

- Reprocessamento das mensagens que caírem nas filas de erro
- Armazenamento persistente dos PDFs, hoje mantidos em memória e perdidos quando o serviço reinicia
- Migrações de banco com Flyway
- Métricas e rastreamento distribuído entre os serviços
- Testes de integração com Testcontainers

## 👨‍💻 Autor

Desenvolvido por [Ruan Pablo](https://github.com/RuanPablo2). Feedbacks e contribuições são bem-vindos!
