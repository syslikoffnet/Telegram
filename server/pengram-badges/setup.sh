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
#   - публичный канал @pengram_badges и бот-админ в нём;
#   - вписать токен бота от @BotFather и свой Telegram id.
# HTTP-сервер не нужен: бот сам публикует бейджи в канал, клиенты
# читают их через Telegram. Открытых портов на VPS не требуется.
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
if [ ! -f "$DEST/bot.channel" ]; then
  printf 'pengram_badges\n' > "$DEST/bot.channel"
fi

echo "==> Установка бота и службы"
bash "$SRC/server/pengram-badges/deploy.sh"

BOT_READY=0
if [ -s "$DEST/bot.token" ]; then
  BOT_READY=1
  systemctl enable --now pengram-badges-bot || true
fi

cat <<EOF

================================================================
 ГОТОВО. Дальше — 3 коротких шага вручную (1 раз):

 1) КАНАЛ. Публичный Telegram-канал @pengram_badges
    (если создан раньше — переиспользуется, ничего делать не надо):
      - добавьте вашего бота АДМИНОМ канала (права по умолчанию).
    (Бот сам создать канал не умеет — Telegram это запрещает ботам.
     Если @pengram_badges занято — скажите разработчику новое имя.)

 2) ТОКЕН БОТА. Создайте бота у @BotFather (/newbot), затем на сервере:
      echo 'ВСТАВЬТЕ_СЮДА_ТОКЕН' > $DEST/bot.token
      systemctl enable --now pengram-badges-bot
    (если BADGES_BOT_TOKEN уже передан при установке — шаг не нужен)

 3) ВАШ ID. Напишите вашему боту в Telegram:  /id
    Бот ответит вашим числовым id. Затем на сервере:
      echo 'ВАШ_ID' > $DEST/bot.admins
    (перезапуск не нужен — бот перечитает файл сам)

 Дальше боту: /grant <userId> <badgeId...> — бейдж сразу появится
 в приложении у пользователя (бот сам публикует новый список).
 Ключ подписи уже сгенерирован на сервере; его публичную часть бот
 публикует в канал сам — приложение подхватит автоматически.
================================================================
EOF

if [ "$BOT_READY" = "1" ]; then
  echo " Бот уже настроен и запущен: остался только канал (шаг 1)."
  echo
fi
