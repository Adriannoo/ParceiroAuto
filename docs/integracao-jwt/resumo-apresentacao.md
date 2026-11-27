# Resumo para a apresentação: autenticação JWT no Angular

Branch `feat/angular-jwt`. O front saiu de **sessão com cookie** (`withCredentials`) para **token JWT no header** `Authorization: Bearer <token>`.

## O fluxo em 30 segundos

```
Login/Cadastro ──POST──▶ back devolve { token, user }
     │
     └─▶ AuthService salva o token no localStorage e o usuário em memória (signal)

Qualquer chamada à API ──▶ authInterceptor coloca "Authorization: Bearer <token>"
     ├─ 401 ─▶ apaga o token e vai para /login com "Sessão expirada"
     ├─ 403 ─▶ aviso "Sem permissão" (continua logado)
     └─ 0   ─▶ aviso "Servidor fora do ar" (mantém o token)

Entrar numa tela restrita ──▶ authGuard
     ├─ sem token ─▶ /login
     ├─ com token e usuário em memória ─▶ libera
     └─ com token sem usuário (F5) ─▶ GET /users/me ─▶ libera ou /login

Logout ──▶ só apaga o token (não existe sessão no servidor para encerrar)
```

## Arquivo por arquivo

### `src/environments/environment.ts` e `environment.development.ts` (novos)
- **O que é:** a URL da API por ambiente. Em desenvolvimento é `http://localhost:8080/api`. Em produção (EC2) é `/api`.
- **Como funciona:** o `fileReplacements` no `angular.json` troca um arquivo pelo outro na hora do build. `ng serve` usa o de desenvolvimento, e `ng build` usa o de produção.
- **Por que `/api`:** é um endereço relativo, então o navegador usa o mesmo domínio de onde o site veio. O nginx repassa `/api` para o Spring. Não tem IP fixo no código, e como é a mesma origem, não precisa de CORS.

### `angular.json`
- Ganhou o `fileReplacements` na configuração `development`, gerado pelo comando `ng generate environments`.

### Os 6 services (`auth`, `company`, `bank-account`, `transaction`, `transaction-category`, `recurrence-rule`)
- Trocaram `'http://localhost:8080/api/...'` por `` `${environment.apiUrl}/...` ``. É o critério "nenhum localhost fixo no código".

### `src/app/models/user.model.ts`
- Nova interface `AuthResponse { token, user }`, com o formato de `dados` no login e no cadastro.

### `src/app/services/auth.service.ts` (o centro da autenticação)
- **`readAuthResponse()`:** é o **único lugar** que conhece o formato do JSON do login. Se o back mudar o formato, muda só aqui. Se a resposta vier sem token, dá erro.
- **`apiErrorMessage()`:** transforma o erro HTTP numa mensagem para a tela: `mensagem` do back, erros de validação (400) ou "Servidor fora do ar" (status 0).
- **`login()` e `register()`:** os dois usam `authenticate()`, que salva o token no `localStorage` e o usuário num `signal`. Por isso o cadastro também já entra no sistema.
- **`getToken()` e `isLoggedIn()`:** leem o token salvo.
- **`checkSession()`:** usado pelo guard. Sem token, devolve `false` sem chamar o servidor. Com o usuário em memória, devolve `true`. Depois de um F5 (memória vazia), busca `/users/me`. Só apaga o token se o `/me` responder **401**. Se o servidor cair, o token fica.
- **`logout()`:** só apaga o token e o usuário. Não chama o back, porque JWT é *stateless* (o servidor não guarda sessão).
- **Por que `localStorage`:** sobrevive ao F5 e a fechar a aba. Ponto fraco: um script malicioso na página (XSS) consegue ler o token. Uma alternativa mais segura seria um cookie `HttpOnly`, mas aí voltaria a complexidade de CORS com credenciais e de CSRF.

### `src/app/services/auth.interceptor.ts` (novo; substitui o `session.interceptor.ts`)
- **Interceptor funcional (`HttpInterceptorFn`):** passa por **todas** as requisições do `HttpClient`, então nenhum service precisa lembrar de enviar o token.
- Só coloca o `Authorization` em URLs que começam com `environment.apiUrl`. O token nunca vai para sites externos.
- **401** (fora do login e do cadastro): apaga o token e navega para `/login?motivo=expirada`. No login, 401 quer dizer senha errada, e a mensagem aparece no formulário.
- **403:** SweetAlert "Sem permissão". O usuário está autenticado, só não pode acessar aquele recurso.
- **Status 0:** SweetAlert "Servidor fora do ar". Status 0 quer dizer que o navegador não recebeu resposta (servidor desligado ou CORS bloqueado).
- Depois de tratar, ele **repassa o erro** (`throwError`), para a tela também poder reagir.

### `src/app/app.config.ts`
- Registra o interceptor: `provideHttpClient(withInterceptors([authInterceptor]))`.

### `src/app/guards/auth.guard.ts`
- **Guard funcional (`CanActivateFn`):** uma função com `inject()`, o padrão atual do Angular. Substitui a classe `implements CanActivate`, que está depreciada.
- Usa `checkSession()`. Se não autorizar, redireciona com `createUrlTree(['/login'])`. Se **tinha token e ele foi apagado** (401), adiciona `?motivo=expirada`.

### `src/app/app.routes.ts`
- A rota do `Layout` (todas as telas internas) usa `canActivate: [authGuard]` e `canActivateChild: [authGuard]`. O guard roda ao entrar e a cada troca de tela filha. Isso é barato porque, depois da primeira vez, o usuário já está em memória.

### `src/app/components/login/login.component.ts`
- No construtor, lê `?motivo=expirada` da URL e mostra "Sessão expirada, entre novamente" no banner de erro.

### `src/app/components/layout/layout.ts`
- `logout()` agora é síncrono: apaga o token, limpa a empresa atual e vai para `/login`.

### Testes (Vitest, `npx ng test --watch=false`): 54 passando
- **`auth.service.spec.ts`:** login e cadastro salvam o token; logout não chama o back; resposta sem token é rejeitada; `/me` só depois do F5; 401 apaga o token; mensagens de senha inválida e de servidor fora do ar.
- **`auth.interceptor.spec.ts` (novo):** Bearer só para a API e sem cookie; 401 redireciona (menos no login); 403 e status 0 mostram aviso sem deslogar.
- **`auth.guard.spec.ts` (novo):** sem token bloqueia; com token busca `/me`; token inválido mostra "sessão expirada"; servidor fora não apaga o token.
- **`session.interceptor.spec.ts`:** removido, junto com o interceptor de cookie.
- **`company-context.spec.ts` e `transaction-services.spec.ts`:** passaram a usar `environment.apiUrl`. O teste da sidebar não espera mais `/users/logout`.

## Como demonstrar

1. **Sem login:** abra `/dashboard` e veja que vai para `/login`.
2. **Cadastro:** cadastre um usuário e veja que ele entra direto. No DevTools, em Application > Local Storage, aparece `parceiro-auto:token`.
3. **Header:** na aba Network, qualquer chamada mostra `Authorization: Bearer ...`.
4. **F5:** a página continua logada e o nome do usuário reaparece (vem do `/users/me`).
5. **Token inválido:** no Console, rode `localStorage.setItem('parceiro-auto:token','x')` e dê F5. Aparece "Sessão expirada, entre novamente".
6. **Logout:** o token some do Local Storage, e `/dashboard` volta para o login.
7. **Produção:** rode `npm run build` e depois `grep -r localhost dist/`. Não encontra nada.

## Perguntas prováveis do professor

- **Qual a diferença entre interceptor e guard?** O interceptor age nas **requisições HTTP** (coloca o token e trata 401 e 403). O guard age na **navegação entre telas** (decide se a rota pode abrir).
- **Por que 401 desloga e 403 não?** 401 quer dizer "não sei quem você é" (o token é inválido). 403 quer dizer "sei quem você é, mas você não pode isso".
- **O guard protege os dados?** Não. Ele só melhora a experiência. Quem protege os dados é o **backend**, validando o token em toda requisição. O front pode ser burlado.
- **Por que o logout não chama o servidor?** O JWT é *stateless*: o servidor não guarda sessão, só valida a assinatura e a expiração do token. Para "sair", basta apagar o token. Ele continua válido até expirar, e por isso a expiração é curta.
- **Onde fica o segredo do JWT?** Só no backend, na variável de ambiente `JWT_SECRET`. O front nunca vê o segredo, só guarda e envia o token.
- **Por que tirou o `withCredentials`?** Ele servia para o navegador mandar o cookie de sessão. Agora a identificação vai no header `Authorization`.
