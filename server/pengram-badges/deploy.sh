#!/usr/bin/env bash
# Pengram Badges — деплой на чистую Ubuntu (22.04) одной командой от root:
#   sudo bash deploy.sh
# Повторный запуск безопасен: данные (data.json) и токен не затираются.
set -euo pipefail

PORT="${BADGES_PORT:-18080}"
SVC_USER="pengrambdg"
DEST="/opt/pengram-badges"
SRC_DIR="$(cd "$(dirname "$0")" && pwd)"

echo "==> Проверка python3"
if ! command -v python3 >/dev/null 2>&1; then
  apt-get update -qq
  apt-get install -y -qq python3
fi

echo "==> Пользователь сервиса $SVC_USER"
id -u "$SVC_USER" >/dev/null 2>&1 || useradd --system --no-create-home --shell /usr/sbin/nologin "$SVC_USER"

echo "==> Файлы в $DEST"
mkdir -p "$DEST"
cp -f "$SRC_DIR/server.py" "$DEST/server.py"
cp -f "$SRC_DIR/badges.seed.json" "$DEST/badges.seed.json"
if [ ! -f "$DEST/data.json" ]; then
  cp -f "$SRC_DIR/badges.seed.json" "$DEST/data.json"
  echo "    data.json создан из seed"
fi
if [ ! -f "$DEST/admin.token" ]; then
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -hex 24 > "$DEST/admin.token"
  else
    head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n' > "$DEST/admin.token"
    echo >> "$DEST/admin.token"
  fi
  chmod 600 "$DEST/admin.token"
  echo "    admin.token создан"
fi
chown -R "$SVC_USER:$SVC_USER" "$DEST"
chmod 600 "$DEST/admin.token" 2>/dev/null || true

echo "==> systemd-юнит"
cp -f "$SRC_DIR/pengram-badges.service" /etc/systemd/system/pengram-badges.service
systemctl daemon-reload
systemctl enable --now pengram-badges

echo "==> Файрвол (если есть ufw)"
if command -v ufw >/dev/null 2>&1; then
  ufw allow "$PORT/tcp" comment "pengram-badges" >/dev/null || true
fi

sleep 1
echo "==> Проверка"
curl -fsS "http://127.0.0.1:$PORT/health" || { echo "ОШИБКА: сервер не ответил. Смотрите: journalctl -u pengram-badges -n 30"; exit 1; }
echo

TOKEN="$(cat "$DEST/admin.token")"
echo "================================================================"
echo " ГОТОВО. Сервер бейджей Pengram запущен на порту $PORT"
echo " Публичный API:  http://<IP_сервера>:$PORT/api/v1/profiles"
echo " Токен админа:   $TOKEN"
echo " (лежит в $DEST/admin.token — никому не отдавать!)"
echo
echo " Не забудьте в панели хостера добавить проброс NAT:"
echo "   внешний порт $PORT  ->  внутренний порт $PORT (TCP)"
echo "================================================================"
