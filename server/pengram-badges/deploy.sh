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
echo "==> Ключ подписи payload (signing-key.pem)"
if [ ! -f "$DEST/signing-key.pem" ]; then
  if [ -f "$SRC_DIR/signing-key.pem" ]; then
    cp -f "$SRC_DIR/signing-key.pem" "$DEST/signing-key.pem"
    echo "    signing-key.pem скопирован из папки деплоя"
  else
    echo "    signing-key.pem не найден — генерирую новую ключевую пару."
    echo "    Публичную часть бот сам опубликует в канал"
    echo "    (PGBADGES-PUBKEY), приложение подхватит её автоматически:"
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$DEST/signing-key.pem"
    echo "    Публичный ключ (base64 DER), для справки:"
    openssl rsa -in "$DEST/signing-key.pem" -pubout -outform DER 2>/dev/null | base64 -w0
    echo
  fi
fi
chmod 600 "$DEST/signing-key.pem" 2>/dev/null || true
cp -f "$SRC_DIR/badge-tool.sh" "$DEST/badge-tool.sh"
chmod +x "$DEST/badge-tool.sh"
ln -sf "$DEST/badge-tool.sh" /usr/local/bin/pengram-badge

cp -f "$SRC_DIR/bot.py" "$DEST/bot.py"
cp -f "$SRC_DIR/pengram-badges-bot.service" /etc/systemd/system/pengram-badges-bot.service
systemctl daemon-reload
if [ -f "$SRC_DIR/bot.token" ]; then
  cp -f "$SRC_DIR/bot.token" "$DEST/bot.token"
fi
if [ -f "$DEST/bot.token" ]; then
  chmod 600 "$DEST/bot.token" 2>/dev/null || true
  systemctl enable --now pengram-badges-bot
  echo "    pengram-badges-bot запущен"
else
  echo "    Бот пока не настроен (необязательно): создайте бота у @BotFather,"
  echo "    положите токен в $DEST/bot.token, затем:"
  echo "      systemctl enable --now pengram-badges-bot"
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
echo " Выдача бейджей: pengram-badge grant <userId> <badgeId> [badgeId...]"
echo " Или через Telegram-бота: /grant <userId> <badgeId> (см. README)"
echo " (лежит в $DEST/admin.token — никому не отдавать!)"
echo
echo " HTTP-доступ снаружи работает, только если в панели хостера"
echo " есть проброс NAT на порт $PORT (есть не у всех хостеров)."
echo " Без проброса всё равно работает основной путь — через"
echo " Telegram-канал (бот публикует бейджи, приложение читает их"
echo " через обычное соединение Telegram)."
echo "================================================================"
