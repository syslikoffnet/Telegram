# Сервер бейджей Pengram

Один процесс на VPS (`bot.py`, чистый Python 3, только стандартная
библиотека): Telegram-бот для выдачи + HTTP-сервер для клиентов.

- **Выдача** — через Telegram-бота: панель с кнопками (`/panel`),
  текстовые команды и диплинки из приложения (как в exteraGram).
- **Раздача** — напрямую по HTTP с этого VPS:
  `GET /api/v1/profiles` отдаёт подписанный payload. Канала нет,
  нужен только входящий порт 18080 (при выделенном IP — сразу;
  за NAT — проброс порта в панели хостера).

Требуется: Ubuntu 22.04, Python 3 (уже есть в системе), root-доступ.

## Установка одной командой

```bash
curl -fsSL https://raw.githubusercontent.com/syslikoffnet/Telegram/arena/0155a6d1-telegram/server/pengram-badges/setup.sh | bash
```

Сразу с токеном бота и вашим id (необязательно — можно дописать файлы позже):

```bash
BADGES_BOT_TOKEN='123456:ABC...' BADGES_ADMIN_ID=777001 curl -fsSL https://raw.githubusercontent.com/syslikoffnet/Telegram/arena/0155a6d1-telegram/server/pengram-badges/setup.sh | bash
```

Скрипт ставит зависимости, клонирует репозиторий в `/opt/pengram-src`,
запускает `deploy.sh`: бот и HTTP-сервер в `/opt/pengram-badges`,
ключ подписи (генерируется сам), systemd-служба `pengram-badges-bot`,
правило ufw на порт 18080.

Вручную остаётся (1 раз):

1. Токен бота от @BotFather: `echo 'ТОКЕН' > /opt/pengram-badges/bot.token`,
   затем `systemctl enable --now pengram-badges-bot`
   (или `BADGES_BOT_TOKEN` при установке).
2. Ваш id: написать боту `/id`, затем
   `echo 'ВАШ_ID' > /opt/pengram-badges/bot.admins`.

## Панель с кнопками

Боту `/panel` (или `/start`) — кнопки вместо команд:

- **👤 Профиль** — пришли @username, ссылку t.me/..., число ID или
  перешли сообщение: выдавать можно 👤 юзерам, 👥 чатам и 📢 каналам
  (у чата/канала ID отрицательный, напр. `-1001234567890`, verified
  у них нет) → карточка с названием пира: бейджи, титул, «о себе».
- **🎨 Бейджи** — сетка каталога, тап = выдать/снять у этого юзера.
- **Титул / О себе** — текст сообщением, цвет — кнопками-пресетами
  или своим hex.
- **✅ Verified** — тумблер (работает только для id из `admins` payload).
- **🎨 Каталог** — все определения; карточка бейджа: цвета пресетами
  или hex, удаление. **➕ Новый бейдж** — мастер: id → иконка
  кнопками (spark/gem/shield/crown/bolt/star/fire/heart или текст)
  → цвет пресетами или hex.

Текстовые команды работают как раньше и делают то же самое:
`/grant /set /revoke /show /list /def /deftext /title /verified
/dropdef /status /id`. Из приложения менеджер выдаёт бейджи кнопками
в профиле — приложение открывает бота с диплинком.

Изменения применяются мгновенно: клиент поллит API не чаще раза
в минуту (ETag/304 — трафик только при изменениях).

## API и ключ подписи

`GET /api/v1/profiles` → подписанный payload (тело — JSON, подпись
RSA-2048 в заголовке `X-Pengram-Badges-Signature`, ETag для 304).
Приватный ключ `signing-key.pem` генерируется при установке и лежит
только на сервере. Публичную часть сервер отдаёт заголовком
`X-Pengram-Badges-PublicKey`; клиент принимает новый ключ, только
если им реально проверяется текущий payload (fail-closed), — поэтому
при потере старого сервера новая пара заработает сама. Для надёжности
публичный ключ можно дополнительно вшить в приложение (пришлите его
разработчику — одна константа `PUBLIC_KEY_B64` в `PengramBadges.java`).

## Данные и обслуживание

- Данные: `/opt/pengram-badges/data.json` (каталог при первом запуске —
  из `badges.seed.json`; файл можно править вручную, бот перечитает сам)
- Логи: `journalctl -u pengram-badges-bot -f`
- Перезапуск: `systemctl restart pengram-badges-bot`
- Обновление кода: повторить установку одной командой, `data.json`
  и ключ подписи сохранятся.
- Переменные окружения: `BADGES_PORT` (18080), `BADGES_HOST` (0.0.0.0),
  `BADGES_PUBLIC_URL` (публичный базовый URL для статуса в боте).

## Payload (контракт с клиентом)

```json
{
  "version": 1,
  "updatedAt": 1735689600000,
  "badges": {
    "spark": {"icon": "spark", "color": "#8B5CF6", "color2": "#38BDF8", "name": "Искра"},
    "dev": {"type": "text", "text": "DEV", "color": "#7C5CFF", "color2": "#38BDF8", "name": "Разработчик", "desc": "..."}
  },
  "profiles": [
    {"userId": 7126917488, "badges": ["spark"], "title": "КРУТОЙ",
     "titleColor": "#FFD700", "verified": true, "about": "..."}
  ],
  "admins": [7126917488],
  "bot": "pengram_badges_bot"
}
```

- Бейджи для чатов/каналов — тот же `profiles`, но `userId`
  отрицательный в Bot API форме (`-100<id>` для супергрупп/каналов);
  клиент сам регистрирует обе формы id (`-100...` и `-chat.id`), так
  что бейджи видны в диалогах, шапке чата, профиле и сообщениях.
  Дополнительно бот хранит `peerType`/`peerTitle` — только для
  подписей в панели, клиент их игнорирует.
- `verified` работает только для id из `admins`.
- Порядок у имени: титул → бейджи → verified.
- Клиент сверяет RSA-подпись (fail-closed) и не применяет откат по `updatedAt`.
