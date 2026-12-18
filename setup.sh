#!/usr/bin/env bash
# Provisiona o ParceiroAuto numa EC2 Ubuntu:
# Java 21, PostgreSQL, Nginx, Node, backend via systemd e frontend via Nginx.
# Roda os testes do back e do front ANTES de publicar: se algum falhar, o script
# para e a versao que esta no ar continua rodando.
# Uso: sudo bash setup.sh
set -euo pipefail   # para o script no primeiro erro

REPO_URL="${REPO_URL:-https://github.com/Adriannoo/ParceiroAuto.git}"
BRANCH="${BRANCH:-main}"
APP_DIR="/opt/parceiroauto"
SRC_DIR="$APP_DIR/src"
WEB_DIR="/var/www/parceiroauto"
DB_NAME="parceiro_auto"
DB_TEST_NAME="parceiro_auto_test"   # banco separado, so para os testes de deploy
DB_USER="${DB_USER:-parceiro}"

if [[ "$(id -u)" -ne 0 ]]; then
  echo "Rode com sudo: sudo bash setup.sh"; exit 1
fi

# Unica intervencao manual: a senha do banco (nao fica salva no codigo)
if [[ -z "${DB_PASSWORD:-}" ]]; then
  read -rsp "Defina a senha do banco: " DB_PASSWORD; echo
fi

# Le um valor do deploy anterior (o arquivo de ambiente que o proprio script grava), com ou sem aspas.
env_anterior() { grep -s "^$1=" /etc/parceiroauto.env | cut -d= -f2- | sed -e 's/^"//' -e 's/"$//' || true; }
# E-mail dos codigos (SMTP): vem do ambiente ou fica o valor do deploy anterior. Conferido ja no inicio,
# para nao descobrir a falta so depois de 10 minutos de build.
# Sem servidor (MAIL_HOST, MAIL_PORT), usuario, senha e remetente nenhum codigo sai (cadastro, senha nova,
# entrar com codigo): o deploy para aqui em vez de subir um servidor que finge enviar.
# Gmail: MAIL_HOST=smtp.gmail.com, MAIL_PORT=587, MAIL_PASSWORD = senha de app, MAIL_FROM = o proprio Gmail.
for var in MAIL_HOST MAIL_PORT MAIL_USERNAME MAIL_PASSWORD MAIL_FROM; do
  if [[ -z "${!var:-}" ]]; then
    printf -v "$var" '%s' "$(env_anterior "$var")"
  fi
  if [[ -z "${!var}" ]]; then
    echo "ERRO: $var nao definida. Sem ela nenhum codigo sai por e-mail e o backend nao sobe; defina e rode de novo."
    exit 1
  fi
done
if [[ ! "$MAIL_PORT" =~ ^[0-9]+$ ]]; then
  echo "ERRO: MAIL_PORT precisa ser um numero (Gmail: 587)."
  exit 1
fi

# Garante HOME definido (o Maven Wrapper precisa dele; alguns ambientes, como o
# user data da EC2, executam scripts sem essa variavel)
export HOME="${HOME:-/root}"

# Evita que o apt pare para fazer perguntas
export DEBIAN_FRONTEND=noninteractive NEEDRESTART_MODE=a

echo "==> 1/9 Swap (memoria extra para o build)"
if [[ ! -f /swapfile ]]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "==> 2/9 Pacotes (espera ate 5 min se o apt estiver ocupado)"
apt-get -o DPkg::Lock::Timeout=300 update -y
apt-get -o DPkg::Lock::Timeout=300 install -y git openjdk-21-jdk-headless postgresql nginx nodejs npm openssl
systemctl disable --now apache2 2>/dev/null || true

echo "==> 3/9 Banco de dados (usuario, banco da aplicacao e banco de teste)"
cd /tmp
sudo -u postgres psql -v ON_ERROR_STOP=1 -v usr="$DB_USER" -v pw="$DB_PASSWORD" -v db="$DB_NAME" -v dbt="$DB_TEST_NAME" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'usr')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'usr') \gexec
ALTER ROLE :"usr" WITH PASSWORD :'pw';
SELECT format('CREATE DATABASE %I OWNER %I', :'db', :'usr')
 WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'db') \gexec
-- O banco de teste e recriado a cada deploy: os testes nunca tocam os dados reais
SELECT format('DROP DATABASE IF EXISTS %I', :'dbt') \gexec
SELECT format('CREATE DATABASE %I OWNER %I', :'dbt', :'usr') \gexec
SQL

echo "==> 4/9 Codigo-fonte"
mkdir -p "$APP_DIR"
if [[ -d "$SRC_DIR/.git" ]]; then
  git -C "$SRC_DIR" fetch origin "$BRANCH"
  git -C "$SRC_DIR" checkout "$BRANCH"
  git -C "$SRC_DIR" pull --ff-only origin "$BRANCH"
else
  git clone --branch "$BRANCH" "$REPO_URL" "$SRC_DIR"
fi

echo "==> 5/9 Testes e build do backend"
cd "$SRC_DIR/backend/parceiro_auto_back"
chmod +x mvnw
# verify = compila, roda TODOS os testes (inclusive o de PostgreSQL real) e so entao gera o jar.
# A senha vai por variavel de ambiente, nunca na linha de comando (que aparece no "ps").
if ! TEST_POSTGRES_PASSWORD="$DB_PASSWORD" ./mvnw -q -B clean verify \
      -Dtest.postgres.url="jdbc:postgresql://localhost:5432/$DB_TEST_NAME" \
      -Dtest.postgres.user="$DB_USER"; then
  echo "ERRO: testes do backend falharam. Nada foi publicado; a versao atual continua no ar." >&2
  echo "Relatorios: $SRC_DIR/backend/parceiro_auto_back/target/surefire-reports" >&2
  exit 1
fi

echo "==> 6/9 Testes e build do frontend"
cd "$SRC_DIR/frontend/parceiro_auto_front"
NODE_VERSAO="$(node -p 'process.versions.node' 2>/dev/null || echo 0)"
NODE_MAIOR="${NODE_VERSAO%%.*}"
if (( NODE_MAIOR < 20 )); then
  echo "ERRO: Angular 21 precisa de Node 20.19+ (encontrado: $NODE_VERSAO)." >&2
  echo "Instale o Node 24 LTS (ex.: NodeSource) e rode o script de novo." >&2
  exit 1
fi
if (( NODE_MAIOR >= 25 )); then
  # Node 25+ tem localStorage nativo, que esconde o do jsdom nos testes
  export NODE_OPTIONS="--no-experimental-webstorage"
fi
npm ci --ignore-scripts --no-audit --no-fund
if ! NG_CLI_ANALYTICS=false npm test -- --watch=false; then
  echo "ERRO: testes do frontend falharam. Nada foi publicado; a versao atual continua no ar." >&2
  exit 1
fi
NG_CLI_ANALYTICS=false npm run build

echo "==> 7/9 Publicacao do backend (variaveis de ambiente e servico systemd)"
cp "$SRC_DIR"/backend/parceiro_auto_back/target/*-SNAPSHOT.jar "$APP_DIR/app.jar"
# Reaproveita o segredo do JWT entre deploys: gerar outro derrubaria todas as sessoes
JWT_SECRET="$(env_anterior JWT_SECRET)"
if [[ -z "$JWT_SECRET" ]]; then
  JWT_SECRET="$(openssl rand -base64 48)"
fi
# O systemd le o arquivo com aspas: cada valor vai entre aspas duplas. Aspas, barra invertida
# e quebra de linha mudariam o valor no caminho, entao sao recusadas aqui com aviso claro.
for var in DB_USER DB_PASSWORD JWT_SECRET MAIL_HOST MAIL_PORT MAIL_USERNAME MAIL_PASSWORD MAIL_FROM; do
  case "${!var}" in
    *'"'* | *'\'* | *$'\n'*)
      echo "ERRO: $var tem aspas, barra invertida ou quebra de linha; troque o valor e rode de novo."
      exit 1 ;;
  esac
done
# umask 077: o arquivo ja nasce legivel so pelo root, sem janela com permissao aberta.
# MAIL_MODE fica fixo em smtp: o modo log escreve o codigo no log, e com ele daria para trocar a senha de alguem.
(
  umask 077
  cat > /etc/parceiroauto.env <<EOF
DB_URL="jdbc:postgresql://localhost:5432/$DB_NAME"
DB_USER="$DB_USER"
DB_PASSWORD="$DB_PASSWORD"
JWT_SECRET="$JWT_SECRET"
MAIL_HOST="$MAIL_HOST"
MAIL_PORT="$MAIL_PORT"
MAIL_USERNAME="$MAIL_USERNAME"
MAIL_PASSWORD="$MAIL_PASSWORD"
MAIL_FROM="$MAIL_FROM"
MAIL_MODE="smtp"
EOF
)
chmod 600 /etc/parceiroauto.env

cat > /etc/systemd/system/parceiroauto.service <<EOF
[Unit]
Description=ParceiroAuto backend
After=network.target postgresql.service

[Service]
User=ubuntu
WorkingDirectory=$APP_DIR
EnvironmentFile=/etc/parceiroauto.env
ExecStart=/usr/bin/java -jar $APP_DIR/app.jar
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
EOF
systemctl daemon-reload
systemctl enable parceiroauto
systemctl restart parceiroauto

echo "==> 8/9 Publicacao do frontend"
mkdir -p "$WEB_DIR"
rm -rf "${WEB_DIR:?}"/*
cp -r "$SRC_DIR"/frontend/parceiro_auto_front/dist/parceiro_auto_front/browser/. "$WEB_DIR/"

echo "==> 9/9 Nginx (Angular + proxy da /api + fallback SPA + limite de login)"
cat > /etc/nginx/sites-available/parceiroauto <<'EOF'
# Limita tentativas de login por IP (protege contra forca bruta): 10 por minuto.
limit_req_zone $binary_remote_addr zone=login:10m rate=10r/m;
# Cadastro, confirmacao e reenvio do codigo: 6 por minuto por IP (cada um dispara e-mail ou confere codigo).
limit_req_zone $binary_remote_addr zone=signup:10m rate=6r/m;

server {
    listen 80 default_server;
    server_name _;
    root /var/www/parceiroauto;
    index index.html;

    location = /api/users/login {
        limit_req zone=login burst=5 nodelay;
        limit_req_status 429;
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }

    location ~ ^/api/users(/verify-email(/resend)?|/password-reset(/confirm)?|/login-code(/confirm)?|/me/email(/confirm)?)?$ {
        limit_req zone=signup burst=5 nodelay;
        limit_req_status 429;
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }

    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }

    location / {
        try_files $uri $uri/ /index.html;
    }
}
EOF
ln -sf /etc/nginx/sites-available/parceiroauto /etc/nginx/sites-enabled/parceiroauto
rm -f /etc/nginx/sites-enabled/default
nginx -t
systemctl enable nginx
systemctl restart nginx

IP="$(curl -s --max-time 3 https://checkip.amazonaws.com || echo IP_DA_EC2)"
# A aplicacao ainda nao tem certificado: o acesso e pela porta 80, sem HTTPS
echo "Pronto: abra o endereco $IP no navegador (porta 80)"
echo "Logs do backend: journalctl -u parceiroauto -f"