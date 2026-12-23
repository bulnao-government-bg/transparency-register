#!/usr/bin/env bash
# Еднократна настройка на тестовата Ubuntu машина.
#
# Само приложението е в Docker; PostgreSQL е локална инсталация на хоста
# (docs/local-dev-setup.md, ADR-0001) — затова тук инсталираме Docker Engine
# + PostgreSQL, но НЕ JDK/Maven (build-ът на приложението става вътре в
# Docker image-а, виж trbg-app/Dockerfile).
set -euo pipefail

echo "==> apt update"
sudo apt update

echo "==> Инсталиране на Docker Engine (ако липсва)"
if ! command -v docker &>/dev/null; then
    sudo apt install -y ca-certificates curl
    sudo install -m 0755 -d /etc/apt/keyrings
    sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
    sudo chmod a+r /etc/apt/keyrings/docker.asc
    echo \
      "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu \
      $(. /etc/os-release && echo "$VERSION_CODENAME") stable" | \
      sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
    sudo apt update
    sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
    sudo usermod -aG docker "$USER"
    echo "!! Добавен си в групата 'docker' — нужен е нов login/shell (или 'newgrp docker'), за да проработи без sudo."
else
    echo "Docker вече е инсталиран: $(docker --version)"
fi

echo "==> Проверка на buildx plugin-а (маха 'legacy builder is deprecated' предупреждението — козметично, не блокира build-а)"
if ! docker buildx version &>/dev/null; then
    sudo apt install -y docker-buildx-plugin 2>/dev/null \
        || sudo apt install -y docker-buildx 2>/dev/null \
        || echo "    (не намерен пакет за buildx в наличните хранилища — пропускам, предупреждението остава, но е безобидно)"
fi

# Пакетът на Ubuntu е 14 (22.04) или 16 (24.04), а архив от PG 18 не се възстановява на по-стар сървър.
echo "==> Инсталиране на PostgreSQL 18 (ако липсва)"
if ! command -v pg_ctlcluster &>/dev/null || [[ -z "$(pg_lsclusters -h)" ]]; then
    sudo apt install -y postgresql-common ca-certificates gnupg
    sudo /usr/share/postgresql-common/pgdg/apt.postgresql.org.sh -y
    sudo apt install -y postgresql-18
else
    echo "PostgreSQL вече е инсталиран: $(pg_lsclusters -h)"
fi

echo "==> Активиране на PostgreSQL"
sudo systemctl enable --now postgresql

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ ! -f "$REPO_ROOT/.env" ]]; then
    echo "==> .env липсва — копирам от .env.example"
    cp "$REPO_ROOT/.env.example" "$REPO_ROOT/.env"
fi
# Само DB_* — .env съдържа и стойности с интервали/запетаи (напр.
# TRBG_REGIX_LAW_REASON), нарочно без кавички, защото го чете `docker run
# --env-file` буквално; `source`-нат directly от bash, това чупи с
# "command not found". Затова се извличат само нужните редове, не целият файл.
req() { sed -n "s/^[[:space:]]*$1=\(.*\)/\1/p" "$REPO_ROOT/.env" | tail -n1; }
DB_HOST="$(req DB_HOST)"
DB_PORT="$(req DB_PORT)"
DB_NAME="$(req DB_NAME)"
DB_USER="$(req DB_USER)"
DB_PASSWORD="$(req DB_PASSWORD)"

echo "==> Създаване/синхронизиране на роля '${DB_USER}' и база '${DB_NAME}'"
sudo -u postgres psql -tc "SELECT 1 FROM pg_roles WHERE rolname = '${DB_USER}'" | grep -q 1 \
    && sudo -u postgres psql -c "ALTER ROLE ${DB_USER} WITH PASSWORD '${DB_PASSWORD}';" \
    || sudo -u postgres psql -c "CREATE ROLE ${DB_USER} WITH LOGIN PASSWORD '${DB_PASSWORD}';"
# Паролата се синхронизира при всяко пускане на скрипта, за да не се разминава
# с .env (точно това разминаване счупи първия опит за run на trbg-app).
sudo -u postgres psql -tc "SELECT 1 FROM pg_database WHERE datname = '${DB_NAME}'" | grep -q 1 \
    || sudo -u postgres psql -c "CREATE DATABASE ${DB_NAME} OWNER ${DB_USER};"

echo
echo "Готово. Ако Docker е инсталиран за пръв път, отвори нов shell (или изпълни"
echo "'newgrp docker'), после: ./scripts/pull-and-run-3planes.sh"
