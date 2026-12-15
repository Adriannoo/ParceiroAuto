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
        date last_execution
    }
```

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
