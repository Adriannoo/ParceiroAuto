#!/usr/bin/env bash
# Provisiona o ParceiroAuto numa EC2 Ubuntu:
# Java 21, PostgreSQL, Nginx, Node, backend via systemd e frontend via Nginx.
# Uso: sudo bash setup.sh
set -euo pipefail   # para o script no primeiro erro

REPO_URL="${REPO_URL:-https://github.com/Adriannoo/ParceiroAuto.git}"
BRANCH="${BRANCH:-main}"
APP_DIR="/opt/parceiroauto"
SRC_DIR="$APP_DIR/src"
WEB_DIR="/var/www/parceiroauto"
DB_NAME="parceiro_auto"
DB_USER="${DB_USER:-parceiro}"

if [[ "$(id -u)" -ne 0 ]]; then
  echo "Rode com sudo: sudo bash setup.sh"; exit 1
fi

# Unica intervencao manual: a senha do banco (nao fica salva no codigo)
if [[ -z "${DB_PASSWORD:-}" ]]; then
  read -rsp "Defina a senha do banco: " DB_PASSWORD; echo
fi

# Garante HOME definido (o Maven Wrapper precisa dele; alguns ambientes, como o
# user data da EC2, executam scripts sem essa variavel)
export HOME="${HOME:-/root}"

# Evita que o apt pare para fazer perguntas
export DEBIAN_FRONTEND=noninteractive NEEDRESTART_MODE=a

echo "==> 1/8 Swap (memoria extra para o build)"
if [[ ! -f /swapfile ]]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "==> 2/8 Pacotes (espera ate 5 min se o apt estiver ocupado)"
apt-get -o DPkg::Lock::Timeout=300 update -y
apt-get -o DPkg::Lock::Timeout=300 install -y git openjdk-21-jdk-headless postgresql nginx nodejs npm openssl
systemctl disable --now apache2 2>/dev/null || true

echo "==> 3/8 Banco de dados (usuario e banco, se nao existirem)"
cd /tmp
sudo -u postgres psql -v ON_ERROR_STOP=1 -v usr="$DB_USER" -v pw="$DB_PASSWORD" -v db="$DB_NAME" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'usr')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'usr') \gexec
ALTER ROLE :"usr" WITH PASSWORD :'pw';
SELECT format('CREATE DATABASE %I OWNER %I', :'db', :'usr')
 WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'db') \gexec
SQL

echo "==> 4/8 Codigo-fonte"
mkdir -p "$APP_DIR"
if [[ -d "$SRC_DIR/.git" ]]; then
  git -C "$SRC_DIR" pull --ff-only
else
  git clone --branch "$BRANCH" "$REPO_URL" "$SRC_DIR"
fi

echo "==> 5/8 Build do backend"
cd "$SRC_DIR/backend/parceiro_auto_back"
chmod +x mvnw
./mvnw -q -B clean package -DskipTests
cp target/*-SNAPSHOT.jar "$APP_DIR/app.jar"

echo "==> 6/8 Variaveis de ambiente e servico systemd"
JWT_SECRET="$(openssl rand -base64 48)"
cat > /etc/parceiroauto.env <<EOF
DB_URL=jdbc:postgresql://localhost:5432/$DB_NAME
DB_USER=$DB_USER
DB_PASSWORD=$DB_PASSWORD
JWT_SECRET=$JWT_SECRET
EOF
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

echo "==> 7/8 Build do frontend"
cd "$SRC_DIR/frontend/parceiro_auto_front"
npm ci --ignore-scripts --no-audit --no-fund
NG_CLI_ANALYTICS=false npm run build
mkdir -p "$WEB_DIR"
rm -rf "${WEB_DIR:?}"/*
cp -r dist/parceiro_auto_front/browser/. "$WEB_DIR/"

echo "==> 8/8 Nginx (Angular + proxy da /api + fallback SPA + limite de login)"
cat > /etc/nginx/sites-available/parceiroauto <<'EOF'
# Limita tentativas de login por IP (protege contra forca bruta): 10 por minuto.
limit_req_zone $binary_remote_addr zone=login:10m rate=10r/m;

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
echo "Pronto: https://$IP"
echo "Logs do backend: journalctl -u parceiroauto -f"