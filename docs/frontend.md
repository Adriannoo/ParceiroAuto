# Frontend - ParceiroAuto

Aplicacao do Projeto Integrador feita com Angular 21, TypeScript, Bootstrap, RxJS e SweetAlert2. Permite gerenciar empresas, contas, categorias, movimentacoes e regras de recorrencia, alem de consultar indicadores e relatorios.

## Como executar

Com Node.js e npm compativeis com Angular 21, entre em `frontend/parceiro_auto_front`:

```sh
npm ci
npm start
```

Acesse `http://localhost:4200`. O login de exemplo e `gustavo@empresa.com`, senha `123456`; ele abre um ambiente de oficina populado com contas e movimentacoes. Novos usuarios comecam sem empresa e sao direcionados para o cadastro dela. Para as telas de negocio, mantenha o backend em `http://localhost:8080` e o PostgreSQL configurado conforme o README principal. Use `localhost`, pois a origem precisa ser aceita pelo CORS da API.

O endereco da API vem de `src/environments`: `environment.development.ts` usa `http://localhost:8080/api` (`ng serve`) e `environment.ts` usa `/api` (`ng build`, producao no EC2, onde o nginx repassa `/api` para o Spring). O `fileReplacements` do `angular.json` troca um arquivo pelo outro. Nenhum service tem endereco fixo.

O login e o cadastro usam a API do backend e recebem um token JWT, salvo no localStorage. Depois do cadastro o usuario ja entra no sistema, e a primeira tela abre o formulario para cadastrar uma empresa. O logout apenas apaga o token no navegador. Senhas nao ficam no localStorage. Detalhes na secao [Autenticacao com JWT](#autenticacao-com-jwt).

## Organizacao

Os caminhos abaixo ficam dentro de `src/app`:

| Local | Responsabilidade |
|---|---|
| `components` | Login, cadastro e layout com menu lateral. |
| `pages` | Telas organizadas por funcionalidade. Cada area pode ter seu service e model. |
| `models` | Tipos compartilhados, como usuario e `ApiResponse<T>`. |
| `services` | Autenticacao com JWT, interceptor HTTP e selecao da empresa atual. |
| `guards` | `authGuard`: bloqueia as telas internas sem token. |
| `app.routes.ts` | Rotas, incluindo `children` para empresas, contas e movimentacoes. |
| `app.config.ts` | Configuracao do Router, HttpClient e demais providers. |

O fluxo principal e: **tela -> service Angular -> API -> service Angular -> tela**. O componente controla formulario e exibicao; o service faz as chamadas HTTP; as interfaces definem o formato dos dados.

## Services e API

| Service | Rota base / funcao |
|---|---|
| `CompanyService` | `/api/companies`: empresas e consulta de CNPJ. |
| `BankAccountService` | `/api/bank-accounts`: contas e definicao da conta padrao. |
| `TransactionService` | `/api/transactions`: lancamentos. |
| `TransactionCategoryService` | `/api/transaction-categories`: categorias. |
| `RecurrenceRuleService` | `/api/recurrence-rules`: consulta, edicao e encerramento de recorrencias. |
| `AuthService` | `/api/users`: login, cadastro, token JWT e usuario atual (`/me`). |
| `CurrentCompanyService` | Guarda a empresa selecionada usando signal e localStorage. |

Os tres services financeiros ficam em `pages/transactions`. Categorias e recorrencias foram retiradas do `TransactionService` para cada service atender um controller. Os componentes de dashboard, relatorios, categorias da empresa, lancamentos da empresa, formulario e lista de movimentacoes foram ajustados.

As respostas usam `{ mensagem, dados }`. O trecho `map(response => response.dados)` extrai os dados antes de entrega-los ao componente. O `subscribe` recebe o resultado em `next` e a falha em `error`.

## Autenticacao com JWT

A autenticacao usa token JWT no header `Authorization: Bearer <token>`. Nao ha cookie de sessao nem `withCredentials`.

| Peca | Arquivo | O que faz |
|---|---|---|
| `AuthService` | `services/auth.service.ts` | `login` e `register` salvam o token (`parceiro-auto:token`) e o usuario. `readAuthResponse` e o unico ponto que le o formato `{ dados: { token, user } }`. `checkSession` e usado pelo guard: sem token retorna falso; apos F5 busca `GET /api/users/me`. `logout` so apaga o token. |
| `authInterceptor` | `services/auth.interceptor.ts` | Interceptor funcional registrado em `app.config.ts`. Envia o Bearer apenas para `environment.apiUrl`. Em 401 (fora de login e cadastro) apaga o token e abre `/login?motivo=expirada`. Em 403 mostra "Sem permissao". Em status 0 mostra "Servidor fora do ar". |
| `authGuard` | `guards/auth.guard.ts` | `CanActivateFn` usado em `canActivate` e `canActivateChild` do layout. Sem token envia para `/login`; com token invalido envia para `/login` com "Sessao expirada". |
| Login | `components/login` | Mostra a `mensagem` do backend (ex.: login invalido) e "Sessao expirada, entre novamente" quando a URL tem `motivo=expirada`. |

Mensagens de erro na tela:

| Situacao | Status | Feedback |
|---|---|---|
| Login ou senha invalidos | 401 em `/users/login` | banner no formulario com a `mensagem` do backend |
| Token ausente, invalido ou expirado | 401 | volta ao login com "Sessao expirada, entre novamente" |
| Recurso de outro usuario | 403 | alerta "Sem permissao"; o usuario continua logado |
| Servidor fora do ar | 0 | alerta "Servidor fora do ar"; o token e mantido |

O contrato esperado do backend e um teste de aceitacao com `curl` estao em [integracao-jwt](integracao-jwt/contrato-backend.md).

## Metodos dos services financeiros

| Service | Metodos e finalidade |
|---|---|
| `TransactionService` | `list` lista lancamentos; `listByCompany` filtra por empresa; `findById` busca um registro; `create`, `update` e `delete` cadastram, alteram e excluem. |
| `TransactionCategoryService` | `listCategoriesByCompany` consulta categorias ativas; `createCategory` cria; `updateCategory` altera; `deleteCategory` solicita a inativacao na API. |
| `RecurrenceRuleService` | `listNextRecurringByCompany` consulta as proximas recorrencias com limite; `listRecurringByCompany` lista as regras da empresa; `updateRecurrence` altera frequencia e data final; `deleteRecurrence` encerra a regra. |

Os metodos e endpoints foram preservados na separacao. As regras de recorrencia consultam datas previstas, mas nao criam novos lancamentos automaticamente.

## Modais e SweetAlert2

Os modais Bootstrap foram mantidos. SweetAlert2 aparece nos alertas de "Sem permissao" e "Servidor fora do ar" do `authInterceptor` e no resultado da exclusao de empresas, em `company-list.ts`:

1. `openConfirmation(company)` guarda a empresa e abre o modal existente.
2. `closeConfirmation()` fecha o modal, exceto durante a requisicao.
3. `confirmDeletion()` carrega SweetAlert2 com `import()`, bloqueia novas tentativas e chama o DELETE.
4. No sucesso, fecha o modal, recarrega a lista e mostra o alerta. Na falha, libera o botao, mantem o modal e informa o erro.

O signal `deleting` controla o bloqueio dos botoes e o texto `Excluindo...`. A biblioteca so e carregada quando essa operacao e utilizada.

## Recursos do Angular usados

| Recurso | O que faz |
|---|---|
| `@Component` | Liga a classe ao HTML, estilos e imports da tela. |
| `@Injectable({ providedIn: 'root' })` | Disponibiliza o service para injecao na aplicacao. |
| `inject()` | Obtem uma dependencia, como um service ou HttpClient. |
| `signal()` / `computed()` | Guardam estado reativo e calculam valores derivados. |
| `HttpClient` / `Observable` | Enviam requisicoes e representam seus resultados assincronos. |
| `FormBuilder` / `Validators` | Montam formularios e validam os campos. |
| `@if` / `@for` | Exibem conteudo condicional e listas no template. |
| `children` | Organiza rotas filhas dentro de uma rota principal. |

## Estilos e relatorios

O Bootstrap e carregado uma unica vez pelo `angular.json`. A importacao repetida no `styles.scss` foi removida. Na verificacao realizada, o CSS de producao passou de aproximadamente 383 KB para 231 KB.

Relatorios usam dados da API e filtros no navegador. A exportacao gera uma tabela HTML com extensao `.xls`; nao e um arquivo XLSX nativo. Os modais de escolha de colunas continuam disponiveis.

## Como validar

Na pasta do frontend:

```sh
npm run build
npm test -- --watch=false
```

Na ultima validacao, a compilacao de producao passou sem nenhum `localhost` no `dist/` e os 54 testes passaram, incluindo os de `AuthService`, `authInterceptor` e `authGuard`. Foram adicionados testes dos contratos HTTP dos services separados e da exclusao de empresas (cancelamento, sucesso, erro e bloqueio de requisicao duplicada). Os testes de dashboard e relatorios receberam mocks dos novos services.

No navegador, com backend local, foram conferidos login, cadastro de empresa e conta, conta padrao, criacao e edicao de categoria, criacao e edicao de lancamento, edicao e encerramento de recorrencia, consulta de relatorios, acionamento da exportacao e alertas de exclusao. Os registros temporarios foram removidos. Isso nao significa cobertura de todos os cenarios possiveis.

## Situacao para entrega

- Angular 21 e Bootstrap foram mantidos conforme orientacao aceita para o projeto.
- Modais, SweetAlert2, login, services, interfaces e rotas filhas estao implementados.
- Algumas consultas e exclusoes ainda precisam de mensagens de erro mais claras.
- Categorias inativas continuam vinculadas e podem impedir a exclusao de uma empresa no backend. O alerta informa a falha; a causa nao foi corrigida nesta etapa.
- A compilacao ainda avisa sobre tamanho do pacote inicial e formato CommonJS do SweetAlert2.
- Conferir contribuicoes reais dos integrantes, publicar a versao final e entregar ZIP e link do repositorio.

Detalhes por funcionalidade: [empresas](empresa-frontend.md), [contas bancarias](conta-bancaria-frontend.md) e [financeiro e relatorios](financeiro-frontend.md).

As rotas de negocio da API exigem token JWT valido. O backend filtra empresas e dados financeiros pelos vinculos do usuario do token. Para testar pelo Swagger, execute /api/users/login e envie o token recebido no header `Authorization: Bearer <token>`.

As consultas de categorias aceitam includeInactive=true para preservar os nomes no historico. Por padrao, apenas categorias ativas sao retornadas para novos lancamentos.
