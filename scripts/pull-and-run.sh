#!/usr/bin/env bash
# Работен цикъл за тестовата машина: git pull, build на Docker images за
# trbg-app (вграждащ публичния фронтенд trbg-web-public) и
# trbg-web-backoffice, стартиране на двата на същата машина (Ctrl+C спира и
# маха и двата контейнера).
#
# PostgreSQL е локален на хоста (не в контейнер) — trbg-app се свързва към
# него през host мрежата (--network host), затова localhost:5432 вътре в
# контейнера сочи право към хоста, без промяна в application.yml.
#
# trbg-web-backoffice е с обикновено port mapping (не --network host) — той
# не говори директно с Postgres, само с trbg-app през браузъра на клиента,
# затова не се нуждае от host мрежата. Ако back-office-ът трябва да живее на
# отделна/вътрешна машина (по-добро физическо разделяне — виж
# trbg-web-backoffice/README.md), стартирайте само неговия блок оттам,
# вместо на тестовата машина на trbg-app.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

APP_IMAGE_TAG="trbg-app:local"
APP_CONTAINER_NAME="trbg-app"
APP_DATA_VOLUME="trbg-app-data"
BACKOFFICE_IMAGE_TAG="trbg-web-backoffice:local"
BACKOFFICE_CONTAINER_NAME="trbg-web-backoffice"

echo "==> git pull (клон: $(git rev-parse --abbrev-ref HEAD))"
git pull --ff-only

if [[ ! -f .env ]]; then
    echo "==> .env липсва — копирам от .env.example (редактирайте паролата/JWT ключа, ако е нужно)"
    cp .env.example .env
fi

# TRBG_JWT_SECRET е задължителен — trbg-app отказва старт без него (fail-fast в JwtService).
# Проверяваме тук, за да дадем ясно съобщение вместо stack trace от контейнера.
JWT_SECRET_LINE="$(sed -n 's/^[[:space:]]*TRBG_JWT_SECRET=\(.*\)/\1/p' .env | tail -n1)"
if [[ -z "${JWT_SECRET_LINE//[[:space:]]/}" ]]; then
    echo "!! TRBG_JWT_SECRET липсва в .env. Генерирайте уникален ключ и го впишете:"
    echo "   TRBG_JWT_SECRET=\$(openssl rand -base64 48)"
    exit 1
fi

if ! grep -qE '^[[:space:]]*TRBG_EAUTH_MODE=(mock|saml)' .env; then
    echo "!! TRBG_EAUTH_MODE липсва в .env: saml (реален вход) или mock (само за разработка, вход с ЕГН без проверка)."
    exit 1
fi

# Само портът на back-office контейнера ни трябва в самия скрипт — не source-ваме
# целия .env (стойности с интервали/спец. символи, напр. TRBG_MAIL_FROM, чупят
# `source`). Всичко останало отива в контейнера през `docker run --env-file`.
BACKOFFICE_PORT="$(sed -n 's/^[[:space:]]*TRBG_BACKOFFICE_PORT=\([0-9]\+\).*/\1/p' .env | tail -n1)"
BACKOFFICE_PORT="${BACKOFFICE_PORT:-8081}"

# Дневниците на контейнерите: най-много 10 файла по 50 MB на контейнер, иначе растат, докато запълнят диска.
LOG_OPTS=(--log-driver json-file --log-opt max-size=50m --log-opt max-file=10)

echo "==> docker build -t ${APP_IMAGE_TAG}"
# --pull: иначе build-ът ползва вече сваления базов образ и пропуска поправките по сигурността в него.
docker build --pull -f trbg-app/Dockerfile -t "$APP_IMAGE_TAG" .

echo "==> docker build -t ${BACKOFFICE_IMAGE_TAG}"
docker build --pull -f trbg-web-backoffice/Dockerfile -t "$BACKOFFICE_IMAGE_TAG" trbg-web-backoffice

echo "==> Спиране на предишни контейнери (ако има)"
docker rm -f "$APP_CONTAINER_NAME" &>/dev/null || true
docker rm -f "$BACKOFFICE_CONTAINER_NAME" &>/dev/null || true

cleanup() {
    echo "==> Спиране на ${BACKOFFICE_CONTAINER_NAME}"
    docker rm -f "$BACKOFFICE_CONTAINER_NAME" &>/dev/null || true
}
trap cleanup EXIT

echo "==> Стартиране на ${BACKOFFICE_CONTAINER_NAME} (http://localhost:${BACKOFFICE_PORT})"
docker run -d --rm "${LOG_OPTS[@]}" -p "${BACKOFFICE_PORT}:80" --name "$BACKOFFICE_CONTAINER_NAME" "$BACKOFFICE_IMAGE_TAG"

echo "==> Стартиране на ${APP_CONTAINER_NAME} (http://localhost:8080, Ctrl+C спира и двата контейнера)"
# Named volume за /app/data: там SealCertificateProvider пази seal.p12 —
# keypair-ът на институционалния печат. Без него всеки рестарт на контейнера
# (--rm) генерира НОВ self-signed сертификат и старите подпечатани декларации
# спират да са проверими срещу текущия. Docker копира собствеността от image-а
# (trbg, виж trbg-app/Dockerfile) при първото създаване на volume-а.
docker run --rm "${LOG_OPTS[@]}" --network host --env-file .env \
    -v "$APP_DATA_VOLUME:/app/data" \
    --name "$APP_CONTAINER_NAME" "$APP_IMAGE_TAG"
