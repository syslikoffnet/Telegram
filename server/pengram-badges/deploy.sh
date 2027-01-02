#!/usr/bin/env bash
# Pengram Badges — деплой бота на чистую Ubuntu (22.04) одной командой от root:
#   sudo bash deploy.sh
# Повторный запуск безопасен: данные (data.json) и ключ подписи не затираются.
set -euo pipefail

SVC_USER="pengrambdg"
PORT="${BADGES_PORT:-18080}"
DEST="/opt/pengram-badges"
SRC_DIR="$(cd "$(dirname "$0")" && pwd)"

echo "==> Проверка python3/openssl"
MISSING=""
command -v python3 >/dev/null 2>&1 || MISSING="$MISSING python3"
command -v openssl >/dev/null 2>&1 || MISSING="$MISSING openssl"
if [ -n "$MISSING" ]; then
  apt-get update -qq
  # shellcheck disable=SC2086
  apt-get install -y -qq $MISSING
fi

echo "==> Пользователь сервиса $SVC_USER"
id -u "$SVC_USER" >/dev/null 2>&1 || useradd --system --no-create-home --shell /usr/sbin/nologin "$SVC_USER"

echo "==> Файлы в $DEST"
mkdir -p "$DEST"
cp -f "$SRC_DIR/bot.py" "$DEST/bot.py"
cp -f "$SRC_DIR/badges.seed.json" "$DEST/badges.seed.json"
if [ ! -f "$DEST/data.json" ]; then
  cp -f "$SRC_DIR/badges.seed.json" "$DEST/data.json"
  echo "    data.json создан из seed"
fi
echo "==> Ключ подписи payload (signing-key.pem)"
if [ ! -f "$DEST/signing-key.pem" ]; then
  if [ -f "$SRC_DIR/signing-key.pem" ]; then
    cp -f "$SRC_DIR/signing-key.pem" "$DEST/signing-key.pem"
    echo "    signing-key.pem скопирован из папки деплоя"
  else
    echo "    signing-key.pem не найден — генерирую новую ключевую пару."
    echo "    Публичную часть бот отдаёт клиентам заголовком ротации"
    echo "    (X-Pengram-Badges-PublicKey), приложение подхватит её автоматически:"
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$DEST/signing-key.pem"
    echo "    Публичный ключ (base64 DER), для справки:"
    openssl rsa -in "$DEST/signing-key.pem" -pubout -outform DER 2>/dev/null | base64 -w0
    echo
  fi
fi
chmod 600 "$DEST/signing-key.pem" 2>/dev/null || true

cp -f "$SRC_DIR/pengram-badges-bot.service" /etc/systemd/system/pengram-badges-bot.service
systemctl daemon-reload
if [ -f "$SRC_DIR/bot.token" ]; then
  cp -f "$SRC_DIR/bot.token" "$DEST/bot.token"
fi
if [ -f "$DEST/bot.token" ]; then
  chmod 600 "$DEST/bot.token" 2>/dev/null || true
  systemctl enable pengram-badges-bot
  systemctl restart pengram-badges-bot
  echo "    pengram-badges-bot перезапущен (свежий код)"
else
  echo "    Бот пока не настроен: создайте бота у @BotFather,"
  echo "    положите токен в $DEST/bot.token, затем:"
  echo "      systemctl enable --now pengram-badges-bot"
fi

chown -R "$SVC_USER:$SVC_USER" "$DEST"

echo "==> Файрвол (если есть ufw): порт $PORT"
if command -v ufw >/dev/null 2>&1; then
  ufw allow "$PORT/tcp" comment "pengram-badges" >/dev/null || true
fi

echo "================================================================"
echo " ГОТОВО. Бот бейджей Pengram установлен."
echo " API для приложения: http://<IP_сервера>:$PORT/api/v1/profiles"
echo " Дальше вручную (1 раз):"
echo "  1) токен бота: $DEST/bot.token (если ещё не положен), затем:"
echo "       systemctl enable --now pengram-badges-bot"
echo "  2) ваш id: напишите боту /id -> echo ID > $DEST/bot.admins"
echo "  3) в боте: /panel — выдача кнопками (профиль, бейджи, цвета)."
echo " Из входящих портов нужен только $PORT (открыт выше через ufw,"
echo " если есть); если VPS за NAT — пробросьте порт $PORT в панели хостера."
echo " Логи: journalctl -u pengram-badges-bot -f"
echo "================================================================"
