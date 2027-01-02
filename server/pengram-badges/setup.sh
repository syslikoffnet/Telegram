#!/usr/bin/env bash
# Pengram Badges — установка одной командой на VPS (Ubuntu/Debian, от root):
#
#   curl -fsSL https://raw.githubusercontent.com/syslikoffnet/Telegram/arena/0155a6d1-telegram/server/pengram-badges/setup.sh | bash
#
# Что делает само:
#   1. ставит git/python3/openssl, если их нет;
#   2. клонирует репозиторий в /opt/pengram-src (повторный запуск обновляет);
#   3. запускает deploy.sh: бот в /opt/pengram-badges, ключ подписи
#      (генерируется сам, если нет), systemd-служба pengram-badges-bot;
#   4. если переданы BADGES_BOT_TOKEN и/или BADGES_ADMIN_ID — записывает их
#      и запускает бота сразу.
# Что остаётся сделать вручную (печатается в конце):
#   - вписать токен бота от @BotFather и свой Telegram id.
# Бейджи раздаются клиентам напрямую по HTTP с этого VPS
# (порт 18080); канал не нужен.
set -euo pipefail

REPO_URL="${BADGES_REPO:-https://github.com/syslikoffnet/Telegram.git}"
BRANCH="${BADGES_BRANCH:-arena/0155a6d1-telegram}"
SRC="/opt/pengram-src"
DEST="/opt/pengram-badges"

if [ "$(id -u)" -ne 0 ]; then
  echo "ОШИБКА: нужны права root. Запустите так:" >&2
  echo "  curl -fsSL https://raw.githubusercontent.com/syslikoffnet/Telegram/arena/0155a6d1-telegram/server/pengram-badges/setup.sh | sudo bash" >&2
  exit 1
fi

echo "==> Зависимости (git, python3, openssl, curl)"
MISSING=""
command -v git >/dev/null 2>&1 || MISSING="$MISSING git"
command -v python3 >/dev/null 2>&1 || MISSING="$MISSING python3"
command -v openssl >/dev/null 2>&1 || MISSING="$MISSING openssl"
command -v curl >/dev/null 2>&1 || MISSING="$MISSING curl"
if [ -n "$MISSING" ]; then
  if command -v apt-get >/dev/null 2>&1; then
    apt-get update -qq
    # shellcheck disable=SC2086
    apt-get install -y -qq $MISSING
  else
    echo "ОШИБКА: нет apt-get и отсутствуют:$MISSING" >&2
    exit 1
  fi
fi

echo "==> Код в $SRC (ветка $BRANCH)"
if [ -d "$SRC/.git" ]; then
  git -C "$SRC" fetch --quiet origin "$BRANCH"
  git -C "$SRC" reset --hard --quiet "origin/$BRANCH"
  echo "    обновлено"
else
  rm -rf "$SRC"
  git clone --quiet --branch "$BRANCH" --single-branch "$REPO_URL" "$SRC"
  echo "    клонировано"
fi

# Токен бота и свой id можно передать сразу одной строкой:
#   BADGES_BOT_TOKEN='123:AA...' BADGES_ADMIN_ID=777001 curl ... | bash
mkdir -p "$DEST"
if [ -n "${BADGES_BOT_TOKEN:-}" ]; then
  printf '%s\n' "$BADGES_BOT_TOKEN" > "$DEST/bot.token"
  chmod 600 "$DEST/bot.token"
  echo "==> Токен бота записан из BADGES_BOT_TOKEN"
fi
if [ -n "${BADGES_ADMIN_ID:-}" ]; then
  printf '%s\n' "$BADGES_ADMIN_ID" > "$DEST/bot.admins"
  echo "==> Ваш Telegram id записан из BADGES_ADMIN_ID"
fi
echo "==> Установка бота и службы"
bash "$SRC/server/pengram-badges/deploy.sh"

BOT_READY=0
if [ -s "$DEST/bot.token" ]; then
  BOT_READY=1
  systemctl enable pengram-badges-bot || true
  systemctl restart pengram-badges-bot || true
fi

cat <<EOF

================================================================
 ГОТОВО. Дальше — 2 коротких шага вручную (1 раз):

 1) ТОКЕН БОТА. Создайте бота у @BotFather (/newbot), затем на сервере:
      echo 'ВСТАВЬТЕ_СЮДА_ТОКЕН' > $DEST/bot.token
      systemctl enable --now pengram-badges-bot
    (если BADGES_BOT_TOKEN уже передан при установке — шаг не нужен)

 2) ВАШ ID. Напишите вашему боту в Telegram:  /id
    Бот ответит вашим числовым id. Затем на сервере:
      echo 'ВАШ_ID' > $DEST/bot.admins
    (перезапуск не нужен — бот перечитает файл сам)

 Дальше боту: /panel — панель с кнопками: профиль по ID/@username/
 пересылке, бейджи тумблерами, цвета пресетами, титул и verified.
 API приложения: http://<IP_этого_сервера>:18080/api/v1/profiles
 (если VPS за NAT — пробросьте порт 18080 в панели хостера).
 Ключ подписи уже сгенерирован на сервере; публичную часть бот
 отдаёт клиентам заголовком — приложение подхватит автоматически.
================================================================
EOF

if [ "$BOT_READY" = "1" ]; then
  echo " Бот уже настроен и запущен: остался шаг 2 (ваш id), если не передан."
  echo
fi
