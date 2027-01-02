# Сервер бейджей Pengram

Вся система — один Telegram-бот на VPS (`bot.py`, чистый Python 3,
только стандартная библиотека). Бейджи выдаются через Telegram-бота,
клиенты получают подписанный список из публичного канала
`@pengram_badges` через обычное соединение Telegram. HTTP-сервера,
открытых портов и пробросов NAT не нужно.

Требуется: Ubuntu 22.04, Python 3 (уже есть в системе), root-доступ.

## Установка одной командой

На VPS от root всего одна команда — всё остальное скрипт делает сам
(зависимости, клонирование репозитория, установка бота, генерация
ключа подписи, systemd-служба):

```bash
curl -fsSL https://raw.githubusercontent.com/syslikoffnet/Telegram/arena/0155a6d1-telegram/server/pengram-badges/setup.sh | bash
```

Сразу с токеном бота и вашим id (необязательно — можно дописать файлы позже):

```bash
BADGES_BOT_TOKEN='123456:ABC...' BADGES_ADMIN_ID=777001 curl -fsSL https://raw.githubusercontent.com/syslikoffnet/Telegram/arena/0155a6d1-telegram/server/pengram-badges/setup.sh | bash
```

Вручную остаётся (1 раз):

1. Публичный канал `@pengram_badges` и бот — его админ с правом
   публикации. Если канал от прошлой установки уже есть, он
   переиспользуется как есть (ботов нельзя научить создавать каналы —
   это ограничение самого Telegram).
2. Токен бота от @BotFather: `echo 'ТОКЕН' > /opt/pengram-badges/bot.token`
   (или `BADGES_BOT_TOKEN` при установке), затем
   `systemctl enable --now pengram-badges-bot`.
3. Ваш id: написать боту `/id`, затем
   `echo 'ВАШ_ID' > /opt/pengram-badges/bot.admins`.

## Выдача бейджей через Telegram-бота

Команды в личном чате с ботом (только для id из `bot.admins`):

```
/grant 7126917488 spark crown   — добавить бейджи
/set 7126917488 gem             — заменить список
/revoke 7126917488              — снять всё
/show 7126917488                — посмотреть
/list                           — весь список и каталог
/def ruby gem #FF3B5C #FF9F43   — новое определение (иконка)
/deftext VIP VIP #FF3B5C #FF9F43 — текстовый бейдж
/title 7126917488 КРУТОЙ #FFD700 — титул у имени (- — снять)
/verified 7126917488 on|off     — verified-печать
/dropdef ruby                   — удалить определение
/publish                        — переопубликовать в канал сейчас
```

Каждая команда сразу перепубликовывает подписанный список в канал;
клиент подхватывает его при ближайшей проверке (не чаще раза в минуту).
В приложении менеджер (id в поле `admins` payload) выдаёт бейджи
кнопками прямо в профиле — приложение открывает бота с диплинком
`badge_grant_<uid>_<badge>`, бот проверяет админа и публикует.

## Ключ подписи

Приватный ключ `signing-key.pem` генерируется при установке и лежит
только на сервере. Публичную часть бот публикует в канал
(`PGBADGES-PUBKEY:...`); клиент принимает новый ключ, только если им
реально проверяется текущий payload, — поэтому переносить ключи
файлами не нужно, а при потере старого сервера новая пара заработает
сама. Для надёжности публичный ключ можно дополнительно вшить в
приложение (пришлите его разработчику — одна константа
`PUBLIC_KEY_B64` в `PengramBadges.java`).

## Данные и обслуживание

- Данные: `/opt/pengram-badges/data.json` (каталог при первом запуске —
  из `badges.seed.json`; файл можно править вручную, бот перечитает сам)
- Логи: `journalctl -u pengram-badges-bot -f`
- Перезапуск: `systemctl restart pengram-badges-bot`
- Обновление кода: повторить установку одной командой, `data.json`
  и ключ подписи сохранятся.

## Payload (контракт с клиентом)

```json
{
  "version": 1,
  "updatedAt": 1735689600000,
  "badges": {
    "spark": {"icon": "spark", "color": "#7C5CFF", "color2": "#38BDF8"},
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

- Бейджи для чатов/каналов — тот же `profiles`, но `userId` отрицательный.
- `verified` работает только для id из `admins` — печать не раздаётся всем.
- Порядок у имени: титул → бейджи → verified.
- Клиент сверяет RSA-подпись payload (fail-closed) и не применяет
  откат по `updatedAt`.
