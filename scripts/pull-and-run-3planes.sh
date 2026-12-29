#!/usr/bin/env bash
# СРЕЗ 4b (ADR-0003) — целевата топология: trbg-app изолиран на bridge мрежа
# trbg-net, единствен вход = nginx шлюз (контейнерът trbg-web-backoffice, вече
# proxy, не само статичен). Публичната равнина е на СТАНДАРТНИТЕ портове 80
# (HTTP->HTTPS redirect) / 443 (TLS, реален hostname — виж TRBG_PUBLIC_HOSTNAME).
# Служебна (клиентски КЕП) е или на :443 със собствено име (TRBG_BACKOFFICE_HOSTNAME, SNI), или на отделен
# порт :8081; партньорска (:8082) остава по порт, докато не получи собствен домейн.
#
# Замени scripts/pull-and-run.sh. Пълен runbook: docs/deploy-cutover-3-planes.md;
# връщане към предишна версия: docs/backup-restore.md.
#
# Предпоставки (еднократно, на хоста):
#   - Docker Engine 20.10+
#   - PostgreSQL приема връзки от docker bridge подмрежата (gateway IP-то на
#     trbg-net — виж `docker network inspect trbg-net`; НЕ разчитайте на
#     host.docker.internal/host-gateway тук — на Linux то винаги резолвва към
#     gateway-я на ДЕФОЛТНАТА bridge мрежа (docker0), не към custom мрежа
#     като trbg-net, дори контейнерът да е закачен само за нея):
#       listen_addresses = '*'   (или конкретния bridge gateway IP) в postgresql.conf
#       host  trbg  trbg  172.16.0.0/12  scram-sha-256   в pg_hba.conf
#     listen_addresses изисква пълен restart, не reload:
#       sudo systemctl restart postgresql
#   - .env съдържа TRBG_JWT_SECRET и TRBG_INTERNAL_GATEWAY_SECRET (openssl rand -base64 48)
#   - .env съдържа TRBG_EAUTH_MODE=saml (с mock скриптът отказва)
#   - deploy/nginx/certs/{server.crt,server.key,public.crt,public.key}
#       (→ scripts/gen-selfsigned-certs.sh [bo-host] [public-hostname]); trusted-qtsp-bundle.pem се копира
#       автоматично от deploy/nginx/trusted-qtsp-bundle.pem (в git)
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

NET="trbg-net"
APP_IMAGE="trbg-app:local"
APP_NAME="trbg-app"
APP_DATA_VOLUME="trbg-app-data"
GW_IMAGE="trbg-gateway:local"
GW_NAME="trbg-gateway"
CERT_DIR="$REPO_ROOT/deploy/nginx/certs"

# Дневниците на контейнерите: най-много 10 файла по 50 MB на контейнер, иначе растат, докато запълнят диска.
LOG_OPTS=(--log-driver json-file --log-opt max-size=50m --log-opt max-file=10)

# без .git (код, получен като архив) няма какво да се тегли; след `git checkout <версия>` няма клон и git pull
# би спрял скрипта — стартира се точно избраната версия (docs/backup-restore.md, „Връщане към предишна версия“)
if [[ -d .git ]]; then
    if git symbolic-ref -q HEAD >/dev/null; then
        echo "==> git pull (клон: $(git rev-parse --abbrev-ref HEAD))"
        git pull --ff-only
    else
        echo "==> Избрана версия $(git log -1 --format='%h %s') — без git pull"
    fi
fi

[[ -f .env ]] || { echo "!! .env липсва — cp .env.example .env и попълнете"; exit 1; }

# Маха и евентуален trailing " # коментар" на реда (лесно се добавя ръчно в .env, но
# неподрязан чупи стойности, подадени директно в nginx конфиг директиви — виж инцидента
# с TRBG_PUBLIC_HOSTNAME от 2026-10-01, docs/PROJECT_STATUS.md).
req() { sed -n "s/^[[:space:]]*$1=\(.*\)/\1/p" .env | tail -n1 | sed -E 's/[[:space:]]+#.*$//'; }
JWT_SECRET="$(req TRBG_JWT_SECRET)"
[[ -n "${JWT_SECRET//[[:space:]]/}" ]] || { echo "!! TRBG_JWT_SECRET липсва в .env"; exit 1; }
GATEWAY_SECRET="$(req TRBG_INTERNAL_GATEWAY_SECRET)"
[[ -n "${GATEWAY_SECRET//[[:space:]]/}" ]] || { echo "!! TRBG_INTERNAL_GATEWAY_SECRET липсва в .env (openssl rand -base64 48)"; exit 1; }

# Пробният вход (mock) пуска всеки с чуждо ЕГН, вкл. като администратор — тук се допуска само реалната еАвт.
EAUTH_MODE="$(req TRBG_EAUTH_MODE | tr -d '[:space:]')"
[[ "${EAUTH_MODE,,}" == "saml" ]] || { echo "!! TRBG_EAUTH_MODE в .env трябва да е saml (сега: '${EAUTH_MODE}')"; exit 1; }

# QTSP bundle-ът е в git (публични root + междинни CA на B-Trust/StampIT/Evrotrust) — винаги се подменя с
# версията от repo-то, за да няма ръчно поставен непълен файл (само междинни CA без root = "unable to get issuer").
mkdir -p "$CERT_DIR"
cp "$REPO_ROOT/deploy/nginx/trusted-qtsp-bundle.pem" "$CERT_DIR/trusted-qtsp-bundle.pem"

for f in server.crt server.key public.crt public.key trusted-qtsp-bundle.pem; do
    [[ -f "$CERT_DIR/$f" ]] || { echo "!! Липсва $CERT_DIR/$f (виж коментара в началото на скрипта)"; exit 1; }
done

PUBLIC_PORT="$(req TRBG_PUBLIC_PORT)";         PUBLIC_PORT="${PUBLIC_PORT:-80}"
PUBLIC_SSL_PORT="$(req TRBG_PUBLIC_SSL_PORT)"; PUBLIC_SSL_PORT="${PUBLIC_SSL_PORT:-443}"
# "_" (по подразбиране) = приема всеки Host хедър, работи и чисто по IP; задайте реалния
# hostname (напр. tr-test.bulnao.government.bg), щом DNS записът е готов — виж public.crt CN-а.
PUBLIC_HOSTNAME="$(req TRBG_PUBLIC_HOSTNAME)"; PUBLIC_HOSTNAME="${PUBLIC_HOSTNAME:-_}"
# Адрес на F5/WAF пред шлюза — само от него се доверяваме на X-Forwarded-For (реален клиентски IP
# за limit_req/логовете). Празно/липсва = няма доверен прокси (127.0.0.1, безопасният default).
TRUSTED_PROXY="$(req TRBG_TRUSTED_PROXY)"; TRUSTED_PROXY="${TRUSTED_PROXY:-127.0.0.1}"
BO_PORT="$(req TRBG_BACKOFFICE_PORT)";     BO_PORT="${BO_PORT:-8081}"
# Служебна равнина на :443 с отделно име (SNI), напр. tr-test-bo.bulnao.government.bg — без отворен :8081 и без
# SSH тунел. Името ТРЯБВА да сочи ДИРЕКТНО към този хост (вътрешен DNS/hosts), НЕ през F5: F5 терминира TLS и
# клиентският КЕП сертификат не би стигнал до nginx. Празно = служебна на отделен порт :${BO_PORT} (по подразбиране 8081).
BO_HOSTNAME="$(req TRBG_BACKOFFICE_HOSTNAME)"
if [[ -n "${BO_HOSTNAME//[[:space:]]/}" ]]; then
    BO_LISTEN="$PUBLIC_SSL_PORT"; BO_SERVER_NAME="$BO_HOSTNAME"; BO_PUBLISH=()
    BO_SUMMARY="служебна https://${BO_HOSTNAME}:${PUBLIC_SSL_PORT} (КЕП)"
else
    BO_LISTEN="8081"; BO_SERVER_NAME="_"; BO_PUBLISH=(-p "${BO_PORT}:8081")
    BO_SUMMARY="служебна :${BO_PORT} (КЕП)"
fi
PARTNER_PORT="$(req TRBG_PARTNER_PORT)";   PARTNER_PORT="${PARTNER_PORT:-8082}"

echo "==> docker network ${NET}"
docker network inspect "$NET" &>/dev/null || docker network create "$NET"
# "host-gateway" (--add-host) резолвва винаги към gateway-я на ДЕФОЛТНАТА bridge
# мрежа (docker0, обичайно 172.17.0.1), не към gateway-я на custom мрежата, към
# която е закачен контейнерът — затова взимаме реалния IP на $NET директно.
HOST_GATEWAY_IP="$(docker network inspect "$NET" -f '{{(index .IPAM.Config 0).Gateway}}')"

echo "==> docker build ${APP_IMAGE}"
# --pull: иначе build-ът ползва вече сваления базов образ и пропуска поправките по сигурността в него.
docker build --pull -f trbg-app/Dockerfile -t "$APP_IMAGE" .
echo "==> docker build ${GW_IMAGE}"
docker build --pull -f trbg-web-backoffice/Dockerfile.gateway -t "$GW_IMAGE" .

docker rm -f "$APP_NAME" "$GW_NAME" &>/dev/null || true

echo "==> Стартиране на ${APP_NAME} (само на ${NET}, без публикувани портове)"
# DB_HOST се override-ва тук — .env може да пази localhost за локален `mvn spring-boot:run`.
docker run -d --restart unless-stopped --name "$APP_NAME" --network "$NET" "${LOG_OPTS[@]}" \
    --env-file .env -e DB_HOST="$HOST_GATEWAY_IP" \
    -v "$APP_DATA_VOLUME:/app/data" \
    "$APP_IMAGE"

echo "==> Стартиране на ${GW_NAME} (публична :${PUBLIC_PORT}->:${PUBLIC_SSL_PORT} (${PUBLIC_HOSTNAME}) · ${BO_SUMMARY} · партньорска :${PARTNER_PORT})"
docker run -d --restart unless-stopped --name "$GW_NAME" --network "$NET" "${LOG_OPTS[@]}" \
    -p "${PUBLIC_PORT}:${PUBLIC_PORT}" -p "${PUBLIC_SSL_PORT}:${PUBLIC_SSL_PORT}" \
    "${BO_PUBLISH[@]}" -p "${PARTNER_PORT}:8082" \
    -v "$CERT_DIR:/etc/nginx/certs:ro" \
    -e TRBG_UPSTREAM="${APP_NAME}:8080" \
    -e TRBG_INTERNAL_GATEWAY_SECRET="$GATEWAY_SECRET" \
    -e PUBLIC_LISTEN="${PUBLIC_PORT}" -e PUBLIC_SSL_LISTEN="${PUBLIC_SSL_PORT}" \
    -e BO_LISTEN="$BO_LISTEN" -e PARTNER_LISTEN="8082" -e TRUSTED_PROXY="$TRUSTED_PROXY" \
    -e SERVER_NAME_PUBLIC="$PUBLIC_HOSTNAME" -e SERVER_NAME_BO="$BO_SERVER_NAME" -e SERVER_NAME_PARTNER="_" \
    "$GW_IMAGE"

echo
echo "Готово, и двата контейнера вървят на заден фон (--restart unless-stopped —"
echo "оцеляват и при reboot на хоста)."
echo "  Логове:  docker logs -f trbg-app   /   docker logs -f trbg-gateway"
echo "  Статус:  docker ps --filter name=trbg-"
echo "  Спиране: ./scripts/stop-3planes.sh"
