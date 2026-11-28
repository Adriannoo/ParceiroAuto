#!/usr/bin/env bash
# Teste de aceitacao do JWT no backend (contrato em docs/integracao-jwt/contrato-backend.md).
# Uso, com o backend rodando:  bash docs/integracao-jwt/testar-jwt.sh
# Variaveis opcionais: API (padrao http://localhost:8080/api) e ORIGIN (padrao http://localhost:4200).
# Cria 2 usuarios de teste (teste.jwt.<horario>.a/b@teste.com) e 1 empresa no banco.

API="${API:-http://localhost:8080/api}"
ORIGIN="${ORIGIN:-http://localhost:4200}"
PASS=0; FAIL=0
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT

# req METHOD PATH [TOKEN] [JSON] -> define STATUS, BODY e HEADERS
req() {
  local method="$1" path="$2" token="$3" data="$4"
  local args=(-s -o "$TMP/body" -D "$TMP/headers" -w '%{http_code}' -X "$method" -H "Origin: $ORIGIN")
  [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n "$data" ]] && args+=(-H 'Content-Type: application/json' --data "$data")
  STATUS="$(curl "${args[@]}" "$API$path")"
  BODY="$(cat "$TMP/body" 2>/dev/null)"
  HEADERS="$(tr -d '\r' < "$TMP/headers" 2>/dev/null)"
}

check() { # check "descricao" <condicao...>
  local name="$1"; shift
  if "$@"; then echo "✅ $name"; PASS=$((PASS+1))
  else echo "❌ $name"; echo "     status=$STATUS body=${BODY:0:200}"; FAIL=$((FAIL+1)); fi
}
status_is()   { [[ "$STATUS" = "$1" ]]; }
status_in()   { for s in "$@"; do [[ "$STATUS" = "$s" ]] && return 0; done; return 1; }
body_has()    { grep -q -- "$1" <<< "$BODY"; }
has_cors()    { grep -qi "^access-control-allow-origin: $ORIGIN" <<< "$HEADERS"; }
json_token()  { sed -n 's/.*"token":"\([^"]*\)".*/\1/p' <<< "$BODY"; }
json_id()     { sed -n 's/.*"dados":{[^}]*"id":\([0-9]*\).*/\1/p' <<< "$BODY" | head -1; }

# CNPJ valido aleatorio (para criar empresa sem conflito)
cnpj() {
  local n=() i s d w1=(5 4 3 2 9 8 7 6 5 4 3 2) w2=(6 5 4 3 2 9 8 7 6 5 4 3 2)
  for i in $(seq 1 8); do n+=($((RANDOM % 10))); done; n+=(0 0 0 1)
  s=0; for i in $(seq 0 11); do s=$((s + n[i]*w1[i])); done; d=$((s % 11)); n+=($([[ $d -lt 2 ]] && echo 0 || echo $((11-d))))
  s=0; for i in $(seq 0 12); do s=$((s + n[i]*w2[i])); done; d=$((s % 11)); n+=($([[ $d -lt 2 ]] && echo 0 || echo $((11-d))))
  printf '%s' "${n[@]}"
}

STAMP="$(date +%s)"
USER_A="teste.jwt.$STAMP.a@teste.com"
USER_B="teste.jwt.$STAMP.b@teste.com"

echo "Testando $API (origem $ORIGIN)"
echo

echo "== CORS"
curl -s -o /dev/null -D "$TMP/headers" -X OPTIONS -H "Origin: $ORIGIN" -H 'Access-Control-Request-Method: GET' \
  -H 'Access-Control-Request-Headers: authorization' "$API/users/me" >/dev/null
HEADERS="$(tr -d '\r' < "$TMP/headers")"; STATUS="$(head -1 <<< "$HEADERS" | awk '{print $2}')"
check "Preflight OPTIONS com Authorization responde 2xx" status_in 200 204
check "Preflight libera a origem $ORIGIN" has_cors
check "Preflight libera o header Authorization" grep -qi '^access-control-allow-headers:.*authorization' <<< "$HEADERS"

echo; echo "== Cadastro e login"
req POST /users "" "{\"login\":\"$USER_A\",\"password\":\"123456\",\"name\":\"Teste JWT A\"}"
check "Cadastro responde 200/201" status_in 200 201
check "Cadastro devolve dados.token" body_has '"token":"'
check "Cadastro devolve dados.user" body_has '"user":{'
TOKEN_REGISTER="$(json_token)"

req POST /users/login "" "{\"login\":\"$USER_A\",\"password\":\"123456\"}"
check "Login responde 200" status_is 200
check "Login devolve dados.token" body_has '"token":"'
check "Login devolve dados.user com login" body_has "\"user\":{[^}]*\"login\":\"$USER_A\""
TOKEN_A="$(json_token)"

PAYLOAD="$(cut -d. -f2 <<< "$TOKEN_A" | tr '_-' '/+')"
while [[ $(( ${#PAYLOAD} % 4 )) -ne 0 ]]; do PAYLOAD="$PAYLOAD="; done
CLAIMS="$(base64 -d <<< "$PAYLOAD" 2>/dev/null)"
check "Token tem expiracao (claim exp)" grep -q '"exp"' <<< "$CLAIMS"

req POST /users/login "" "{\"login\":\"$USER_A\",\"password\":\"senha-errada\"}"
check "Senha errada responde 401" status_is 401
check "Senha errada traz mensagem" body_has '"mensagem":"Login ou senha invalidos!"'
check "Senha errada tem header de CORS" has_cors

echo; echo "== Rotas protegidas"
req GET /users/me
check "/me sem token responde 401" status_is 401
check "/me sem token tem header de CORS" has_cors
check "/me sem token usa formato {mensagem, dados:null}" body_has '"dados":null'

req GET /users/me "token-falso"
check "/me com token falso responde 401" status_is 401
check "/me com token falso tem header de CORS" has_cors

req GET /users/me "$TOKEN_A"
check "/me com token valido responde 200" status_is 200
check "/me devolve o usuario do token" body_has "\"login\":\"$USER_A\""

req GET /users/me "$TOKEN_REGISTER"
check "Token do cadastro tambem vale no /me" status_is 200

req GET /companies
check "/companies sem token responde 401" status_is 401

echo; echo "== CSRF desligado e 403"
COMPANY="{\"cnpj\":\"$(cnpj)\",\"legalName\":\"Teste JWT LTDA\",\"tradeName\":\"Teste JWT\",\"legalNature\":\"EI\",\"taxRegime\":\"MEI\",\"size\":\"MEI\",\"postalCode\":\"85851-000\",\"street\":\"Rua Teste\",\"streetNumber\":\"1\",\"neighborhood\":\"Centro\",\"city\":\"Foz do Iguacu\",\"state\":\"PR\",\"phone\":\"(45) 99999-9999\",\"email\":\"empresa@teste.com\",\"active\":true}"
req POST /companies "$TOKEN_A" "$COMPANY"
check "POST /companies com token funciona (CSRF desligado)" status_in 200 201
COMPANY_ID="$(json_id)"

req POST /users "" "{\"login\":\"$USER_B\",\"password\":\"123456\",\"name\":\"Teste JWT B\"}"
TOKEN_B="$(json_token)"
req GET "/companies/${COMPANY_ID:-0}" "$TOKEN_B"
check "Empresa de outro usuario responde 403" status_is 403
forbidden_json() { status_is 403 && body_has '"dados":null'; }
forbidden_cors() { status_is 403 && has_cors; }
check "403 usa formato {mensagem, dados:null}" forbidden_json
check "403 tem header de CORS" forbidden_cors

req GET "/companies/${COMPANY_ID:-0}" "$TOKEN_A"
check "Dono da empresa acessa normalmente (200)" status_is 200

echo
echo "Resultado: $PASS ok, $FAIL falha(s)"
[[ "$FAIL" -eq 0 ]]
