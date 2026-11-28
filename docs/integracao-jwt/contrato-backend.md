# Contrato JWT: o que o frontend espera do backend

O frontend (branch `feat/angular-jwt`) já está pronto para autenticação com JWT. Este documento descreve como o backend precisa responder para as duas partes se encaixarem sem ajustes.

Para conferir a implementação, rode o teste de aceitação com o backend de pé:

```sh
bash docs/integracao-jwt/testar-jwt.sh
```

Cada item mostra ✅ ou ❌. Tudo verde quer dizer que o contrato está cumprido.

## 1. Login e cadastro

`POST /api/users/login` e `POST /api/users` (cadastro) devolvem:

```json
{ "mensagem": "...", "dados": { "token": "...", "user": { "id": 1, "login": "...", "name": "..." } } }
```

- O cadastro também devolve o token. O usuário entra direto no sistema, sem fazer login de novo.
- Login ou senha errados: **401** com `{ "mensagem": "Login ou senha invalidos!", "dados": null }`. O front mostra a `mensagem` na tela.
- Erros de validação (400) continuam no formato atual (`dados` com os campos), que o front já exibe.

> No front, a leitura desse formato fica num lugar só: a função `readAuthResponse` em `src/app/services/auth.service.ts`. Se o formato mudar, avise e ajustamos só ela.

## 2. Rotas protegidas

- O front envia `Authorization: Bearer <token>` em toda chamada para `/api`.
- Rotas públicas: só `POST /api/users`, `POST /api/users/login` e as requisições `OPTIONS` (preflight do CORS). O Swagger pode ficar público, se quiser.
- Token ausente, inválido ou expirado: **401**. O front apaga o token e manda para o login com "Sessão expirada, entre novamente".
- Recurso de outro usuário (por exemplo, a empresa de outro): **403**. O front mostra "Sem permissão" e mantém o usuário logado.
- Nos erros 401 e 403, mantenha o formato `{ "mensagem": "...", "dados": null }`.

## 3. `/me` e logout

- `GET /api/users/me` continua existindo e devolve o usuário do token: `{ "mensagem": "...", "dados": { "id", "login", "name" } }`. O front chama essa rota depois de um F5, para recarregar o nome do usuário.
- O logout é só no front (ele apaga o token). O `POST /api/users/logout` pode ser removido.

## 4. Configuração do Spring Security (checklist)

- [ ] Dependência `spring-boot-starter-security` (critério do professor).
- [ ] **CORS pelo Spring Security:** `http.cors(Customizer.withDefaults())` com um bean `CorsConfigurationSource` (origem `http://localhost:4200`; métodos GET, POST, PUT, DELETE, PATCH, OPTIONS; headers `Content-Type` e `Authorization`). Apague o filtro manual do `CorsConfig`.
  - **Por quê:** o Spring Security roda antes de um `Filter` comum. Se o CORS ficar no filtro manual, o preflight e os 401 saem sem os headers de CORS, o navegador bloqueia a resposta e o front mostra "Servidor fora do ar" em toda tela.
- [ ] **Sem a checagem de origem** que existe hoje no `CorsConfig` (403 em POST quando a `Origin` é diferente do `Host`).
  - **Por quê:** no EC2, atrás do nginx, o `Host` que chega ao Spring é `localhost:8080`, enquanto a `Origin` é o IP público. Isso bloqueia o login. A checagem só fazia sentido com cookie. Com o token no header, ela não é necessária.
- [ ] `csrf(c -> c.disable())`.
  - **Por quê:** com o CSRF ligado (padrão do Spring), todo POST, PUT e DELETE devolve 403. O CSRF só protege autenticação por cookie.
- [ ] `sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))`. Remova o `SessionConfig` e o uso de `HttpSession` no `UserController` e no `CompanyAccessService`.
- [ ] `exceptionHandling(e -> e.authenticationEntryPoint(...))` devolvendo **401** com o JSON acima.
  - **Por quê:** sem token, o Spring responde **403** por padrão. Um `accessDeniedHandler` com o mesmo formato, para o 403, também ajuda.
- [ ] `Allow-Credentials` não é mais necessário, porque não existe mais cookie.
- [ ] No `CompanyAccessService`, empresa que existe mas é de outro usuário: **403**. Hoje é `ResourceNotFoundException`, que vira 404.

## 5. Token e segredo

- [ ] O token tem tempo de expiração definido (claim `exp`), por exemplo `jwt.expiration-ms=3600000` (1 hora).
- [ ] O segredo fica fora do código: `jwt.secret=${JWT_SECRET}` no `application.properties`.
- [ ] Avisar o pessoal do EC2 para exportar `JWT_SECRET` no script de deploy, junto com `DB_PASSWORD`. Use pelo menos 32 caracteres para HS256.

Para rodar localmente (PowerShell, em `backend/parceiro_auto_back`):

```powershell
$env:JAVA_HOME="C:\caminho\do\jdk-21"; $env:DB_PASSWORD="..."; $env:JWT_SECRET="uma-chave-com-pelo-menos-32-caracteres!!"; .\mvnw spring-boot:run
```

## 6. Resumo dos códigos que o front trata

| Situação | Status | O que o front faz |
|---|---|---|
| Login ou senha errados | 401 em `/users/login` | mostra a `mensagem` no formulário |
| Token ausente, inválido ou expirado | 401 em qualquer outra rota | apaga o token e vai para `/login` com "Sessão expirada" |
| Recurso de outro usuário | 403 | aviso "Sem permissão", continua logado |
| Servidor desligado ou CORS bloqueado | 0 (sem resposta) | aviso "Servidor fora do ar", mantém o token |
