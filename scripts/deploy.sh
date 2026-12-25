#!/usr/bin/env bash
# InternMeet Web deploy betigi: uygulamayi ve veritabanini Docker'da baslatir, sonra saglik kontrolu yapar.
# Saglik kontrolu gecmezse loglari yazar ve hata koduyla cikar (pipeline durur).
#
# Kullanim:
#   scripts/deploy.sh               # imaji kaynak koddan kurar (lokal)
#   APP_IMAGE=ghcr.io/emir-canswe/internmeet-web:<sha> scripts/deploy.sh   # hazir imaji kullanir
# Ayarlar deploy/.env dosyasindan okunur (ornek: deploy/.env.example).
set -euo pipefail

cd "$(dirname "$0")/.."
COMPOSE=(docker compose -f deploy/compose.yaml)
PORT="${APP_PORT:-8080}"
BASE_URL="http://localhost:${PORT}"
TIMEOUT="${HEALTH_TIMEOUT:-120}"
EXPECTED_VERSION="${APP_VERSION:-}"

if [[ -f deploy/.env ]]; then
  COMPOSE+=(--env-file deploy/.env)
elif [[ -z "${DB_PASSWORD:-}" ]]; then
  echo "deploy/.env bulunamadi. Once: cp deploy/.env.example deploy/.env (ve sifreleri degistirin)" >&2
  exit 1
fi

if [[ -n "${APP_IMAGE:-}" ]]; then
  echo "==> Hazir imaj kullaniliyor: ${APP_IMAGE}"
  if ! docker image inspect "${APP_IMAGE}" >/dev/null 2>&1; then
    "${COMPOSE[@]}" pull app
  fi
  "${COMPOSE[@]}" up -d --no-build
else
  echo "==> Imaj kaynak koddan kuruluyor"
  "${COMPOSE[@]}" up -d --build
fi

fail() {
  echo "::error::$1" >&2
  echo "==> Uygulama loglari (son 100 satir):" >&2
  "${COMPOSE[@]}" logs --tail=100 app >&2 || true
  exit 1
}

echo "==> Saglik kontrolu: ${BASE_URL}/actuator/health (en fazla ${TIMEOUT} sn)"
deadline=$((SECONDS + TIMEOUT))
until curl -fsS "${BASE_URL}/actuator/health" 2>/dev/null | grep -q '"status":"UP"'; do
  if (( SECONDS >= deadline )); then
    fail "Uygulama ${TIMEOUT} saniyede saglikli duruma gelmedi"
  fi
  sleep 3
done
echo "    UP (veritabani baglantisi dahil)"

echo "==> Duman testi"
check() {
  local path="$1" expected="$2" code
  code=$(curl -s -o /dev/null -w '%{http_code}' "${BASE_URL}${path}")
  if [[ "${code}" != "${expected}" ]]; then
    fail "${path} beklenen ${expected}, gelen ${code}"
  fi
  echo "    ${path} -> ${code}"
}
check / 200
check /login 200
check /api/listings 200
check /student/cv 302         # giris yapilmadan korumali sayfa girise yonlendirir
check /api/student/cv 401     # API'de kimlik dogrulamasi zorunlu

info=$(curl -fsS "${BASE_URL}/actuator/info")
echo "    /actuator/info -> ${info}"
if [[ -n "${EXPECTED_VERSION}" ]] && ! grep -q "\"version\":\"${EXPECTED_VERSION}\"" <<<"${info}"; then
  fail "Calisan surum beklenen (${EXPECTED_VERSION}) degil"
fi

echo "==> Deploy basarili: ${BASE_URL}"
