# Arquitetura

Visão geral do ParceiroAuto em cinco diagramas: implantação, camadas do back, modelo de dados, autenticação e caminho do código até a produção. Detalhes de pacotes e senhas estão em [arquitetura-backend.md](arquitetura-backend.md).

## Implantação na AWS

Uma única EC2. Só a porta 80 fica aberta; Spring Boot e PostgreSQL atendem apenas dentro da máquina.

```mermaid
flowchart LR
    U["Navegador"] -->|"HTTP :80"| N

    subgraph EC2["EC2 · Ubuntu"]
        N["Nginx<br/>limite de login: 10/min por IP"]
        A["Angular 21<br/>arquivos estáticos"]
        S["Spring Boot 4.1<br/>Java 21 · systemd<br/>127.0.0.1:8080"]
        P[("PostgreSQL<br/>127.0.0.1:5432")]
        N -->|"/"| A
        N -->|"/api/*"| S
        S --> P
    end

    S -->|"consulta de CNPJ<br/>(OpenFeign)"| B["BrasilAPI"]
```

## Camadas do back

```mermaid
flowchart TB
    R["Requisição HTTP"] --> F["JwtAuthenticationFilter<br/>lê o Bearer e põe o id do usuário no SecurityContext"]
    F --> SC{"SecurityConfig<br/>rota pública?"}
    SC -->|"não e sem token"| E401["401 · SecurityErrorHandler"]
    SC -->|"sim, ou token válido"| C["controller<br/>DTOs de entrada e saída"]
    C --> SV["service<br/>regras de negócio e acesso por empresa"]
    SV --> RP["repository<br/>Spring Data JPA"]
    RP --> DB[("PostgreSQL<br/>migrations Flyway")]
    SV --> CL["client<br/>BrasilApiClient"]
    C -.->|"exceções"| GH["GlobalExceptionHandler<br/>respostas de erro padronizadas"]
    SV -.-> GH
```

O acesso aos dados de uma empresa passa sempre por `CompanyAccessService`, que confere o vínculo do usuário (`user_company`) e o papel dele (`OWNER`, `MANAGER`...).

## Modelo de dados

Criado pelas migrations `V1` a `V3` do Flyway. `bank_account.version` é o controle de concorrência otimista do saldo (`@Version`).

```mermaid
erDiagram
    app_user ||--o{ user_company : "participa"
    company ||--o{ user_company : "tem membros"
    company ||--o{ bank_account : "possui"
    company ||--o{ transaction_category : "define"
    company ||--o{ transaction : "registra"
    bank_account ||--o{ transaction : "movimenta"
    transaction_category ||--o{ transaction : "classifica"
    transaction ||--o| recurrence_rule : "pode repetir"
    recurrence_rule ||--o{ recurrence_execution : "gerou"
    transaction |o--o| recurrence_execution : "lançamento gerado"
    company ||--o| tax_setting : "paga o DAS"

    app_user {
        bigint id PK
        varchar login UK
        varchar name
        varchar password "hash PBKDF2"
    }
    user_company {
        bigint id PK
        bigint fk_id_company FK
        bigint fk_id_user FK
        varchar role "OWNER, MANAGER..."
    }
    company {
        bigint id PK
        varchar cnpj UK
        varchar legal_name
        varchar trade_name
        varchar tax_regime
        boolean active
    }
    bank_account {
        bigint id PK
        bigint fk_id_company FK
        varchar bank_name
        decimal balance
        boolean default_account
        bigint version "lock otimista"
    }
    transaction_category {
        bigint id PK
        bigint fk_id_company FK
        varchar name "único por empresa"
        varchar type
        boolean active
    }
    transaction {
        bigint id PK
        bigint fk_id_company FK
        bigint fk_id_bank_account FK
        bigint fk_id_transaction_category FK
        varchar type
        decimal value
        date date
        varchar method
    }
    recurrence_rule {
        bigint id PK
        bigint fk_id_transaction FK "único"
        varchar frequency "MONTHLY..."
        date start_date
        date end_date
        date last_execution "cursor do job"
    }
    recurrence_execution {
        bigint id PK
        bigint fk_id_recurrence_rule FK "apaga em cascata"
        date occurrence_date "único com a regra"
        bigint fk_id_transaction FK "nulo se o lançamento for apagado"
        timestamp created_at
    }
    tax_setting {
        bigint id PK
        bigint fk_id_company FK "único, apaga em cascata"
        varchar mode "FIXO ou PERCENTUAL"
        decimal amount "reais ou alíquota"
        int due_day "1 a 28"
        date paid_through "último mês pago"
    }
```

## Recorrência automática e previsão de saldo

Todo dia às 02:00 (fuso de São Paulo), e também quando a aplicação sobe, o `RecurrenceScheduler` transforma em lançamentos as ocorrências vencidas de cada regra. O dono não precisa lançar o aluguel todo mês.

- **Sem duplicar:** cada ocorrência gerada fica em `recurrence_execution`, com chave única (regra, data). A linha da regra é travada (`SELECT ... FOR UPDATE`) durante o processamento, então duas execuções ao mesmo tempo processam a regra uma depois da outra.
- **Sem ressuscitar:** se o dono apagar um lançamento gerado, o registro da ocorrência continua e ela não é criada de novo.
- **Falha isolada:** cada regra roda na própria transação. Uma regra com categoria inativa fica com o cursor parado e é tentada de novo no dia seguinte, sem travar as outras.
- **Atraso:** se o servidor ficou desligado, o job recupera os dias perdidos, no máximo 366 ocorrências por regra a cada execução.
- **Fim do mês:** a ocorrência *n* é sempre `início + n períodos`, então uma regra do dia 31 cai em 28/02 e volta para 31/03.

A previsão (`GET /api/cash-forecast/company/{id}?days=90`) parte do saldo atual de cada conta e soma as ocorrências ainda não lançadas, dia a dia. Ela devolve o primeiro dia negativo e o menor saldo do período. O cálculo é uma função pura (`CashForecast`), testada sem banco.

```mermaid
sequenceDiagram
    participant JOB as RecurrenceScheduler
    participant SVC as RecurrenceExecutionService
    participant DB as PostgreSQL

    JOB->>SVC: regras com cursor antes de hoje
    loop cada regra, em transação própria
        SVC->>DB: trava a regra (FOR UPDATE)
        SVC->>SVC: ocorrências entre o cursor e hoje
        alt ocorrência ainda não registrada
            SVC->>DB: cria o lançamento e atualiza o saldo (@Version)
            SVC->>DB: registra (regra, data) em recurrence_execution
        end
        SVC->>DB: cursor = hoje
    end
    Note over JOB,SVC: erro em uma regra: rollback dela e o laço continua
```

## Ferramentas do dono: saldo livre, uma linha e conferência

Quatro recursos pensados para o dono que cuida sozinho do caixa. Todos são cálculos puros (sem banco, sem relógio), testados à parte, com um serviço fino que só busca os dados:

| Recurso | Cálculo puro | O que faz |
|---|---|---|
| Cofrinho do imposto | `TaxReserve` | Cada mês gera um DAS que vence no mês seguinte: valor fixo (MEI) ou alíquota sobre as entradas lançadas e previstas (Simples). O DAS fica guardado desde o primeiro dia do mês até ser marcado como pago ou vencer. |
| Saldo livre e "posso gastar?" | `FreeBalance` | Soma a previsão de todas as contas e tira o DAS guardado. A simulação subtrai o gasto a partir do dia escolhido; se o saldo livre ficar negativo, procura o primeiro dia em que o mínimo dali em diante aguenta o gasto. |
| Lançamento de uma linha | `QuickEntry` | Lê valor, data (hoje, ontem, dia 5, 10/12), tipo, método e conta das palavras. Categoria, conta e método que faltarem vêm do lançamento mais comum com a mesma palavra-chave. Só monta o rascunho: quem salva é a rota normal de movimentações. |
| Conferência da conta | `Reconciliation`, `Statement` | Pelo saldo real, aponta recorrência faltando, duplicado, tipo trocado ou lançamento a conferir. Pelo extrato (OFX ou texto), casa cada linha com um lançamento de mesmo tipo e valor até 2 dias de diferença e sugere a categoria do resto. |

Nenhuma dessas rotas altera dados, a não ser salvar o DAS e marcar um mês como pago. Uma conta de outra empresa responde 404, como se não existisse.

## Autenticação com JWT

O token não é guardado em cookie: o front o envia no cabeçalho `Authorization` apenas para a API. Sem token, ou com token inválido, a requisição segue anônima e as rotas protegidas respondem 401.

```mermaid
sequenceDiagram
    actor U as Usuário
    participant FE as Angular
    participant SEC as Filtro JWT + SecurityConfig
    participant API as UserController / services
    participant DB as PostgreSQL

    U->>FE: login e senha
    FE->>API: POST /api/users/login (rota pública)
    API->>DB: busca usuário pelo login
    API->>API: PasswordEncoder.matches (PBKDF2)
    API-->>FE: token JWT (expira em 1 h)
    FE->>FE: guarda o token (localStorage)

    U->>FE: abre uma tela
    FE->>SEC: GET /api/... com Authorization: Bearer token
    SEC->>SEC: valida assinatura e expiração, extrai o id
    alt token válido
        SEC->>API: requisição autenticada
        API-->>FE: 200 + dados da empresa do usuário
    else ausente ou inválido
        SEC-->>FE: 401
        FE->>FE: apaga o token e volta ao login ("sessão expirada")
    end
```

## Do código à produção

A CI roda a cada push e PR. Na EC2, o `setup.sh` repete os testes antes de publicar: se algo falhar, nada é trocado e a versão atual continua no ar.

```mermaid
flowchart TB
    PR["push / pull request"] --> CI

    subgraph CI["GitHub Actions"]
        B["Back: mvnw verify<br/>com PostgreSQL real"]
        FR["Front: ng test + build"]
        SH["shellcheck do setup.sh"]
    end

    CI --> M["merge na main"]
    M --> D["sudo bash setup.sh na EC2"]
    D --> TB{"testes do back<br/>(banco de teste separado)"}
    TB -->|"falhou"| X["para · versão atual segue no ar"]
    TB -->|"ok"| TF{"testes do front"}
    TF -->|"falhou"| X
    TF -->|"ok"| PUB["publica o jar (systemd)<br/>e o build do Angular (Nginx)"]
```
