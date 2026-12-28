#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Pengram Badges Bot — управление выдачей бейджей через Telegram-бота.

Зачем: у хостера может не быть проброса NAT-портов, а клиент должен
откуда-то тянуть список бейджей. Решение без единого входящего порта:
бот (long polling, VPS сам ходит в Telegram) публикует тот же самый
подписанный RSA payload в публичный канал, а клиент читает его через
уже существующее MTProto-соединение. Подпись не даёт подделать список
даже при голом HTTP-канале Telegram — клиент сверяет её со встроенным
публичным ключом.

Команды (только админы из bot.admins / BADGES_ADMIN_IDS):
  /grant <userId> <badgeId...>   добавить бейджи
  /set <userId> <badgeId...>     заменить список
  /revoke <userId>               снять все
  /show <userId>                 что у пользователя
  /list                          весь список
  /def <badgeId> <icon> <#c1> [#c2]   новое определение бейджа
  /dropdef <badgeId>             удалить определение
  /publish                       переопубликовать payload в канал
  /channel                       показать канал публикации
  /help                          справка

Канал задаётся файлом bot.channel (имя без @) или BADGES_CHANNEL,
по умолчанию "pengram_badges". Бот должен быть админом этого канала.
Каждое изменение данных = перепубликация; старые сообщения бота
(в пределах запуска) удаляются, чтобы канал оставался чистым.

Формат публикаций (контракт с PengramBadges.java):
  одно сообщение:  <payload>\nPGBADGES-SIG:<base64 подписи>
  несколько:       "PGBADGES-PART i/N" [+ "PGBADGES-SIG:<sig>" в части 1]
                   + "\n" + кусок payload
"""

import importlib.util
import json
import os
import sys
import time
import urllib.error
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))


def _load_server_module():
    spec = importlib.util.spec_from_file_location("pengram_badges_server", os.path.join(HERE, "server.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


srv = _load_server_module()

TOKEN_FILE = os.path.join(HERE, "bot.token")
ADMINS_FILE = os.path.join(HERE, "bot.admins")
CHANNEL_FILE = os.path.join(HERE, "bot.channel")
API_BASE = "https://api.telegram.org"
MAX_MESSAGE = 3500
PART_SIZE = 3000


def log(*args):
    sys.stdout.write("[pengram-badges-bot] " + " ".join(str(a) for a in args) + "\n")
    sys.stdout.flush()


def load_token():
    env = os.environ.get("BADGES_BOT_TOKEN", "").strip()
    if env:
        return env
    try:
        with open(TOKEN_FILE, "r", encoding="utf-8") as fh:
            return fh.read().strip()
    except OSError:
        return ""


def load_admins():
    ids = set()
    env = os.environ.get("BADGES_ADMIN_IDS", "")
    for part in env.replace(",", " ").split():
        try:
            ids.add(int(part))
        except ValueError:
            pass
    try:
        with open(ADMINS_FILE, "r", encoding="utf-8") as fh:
            for line in fh:
                line = line.strip().split("#")[0]
                if line:
                    try:
                        ids.add(int(line.split()[0]))
                    except ValueError:
                        pass
    except OSError:
        pass
    return ids


def load_channel():
    env = os.environ.get("BADGES_CHANNEL", "").strip().lstrip("@")
    if env:
        return env
    try:
        with open(CHANNEL_FILE, "r", encoding="utf-8") as fh:
            value = fh.read().strip().lstrip("@")
            if value:
                return value
    except OSError:
        pass
    return "pengram_badges"


def _der_len(length):
    if length < 128:
        return bytes([length])
    raw = length.to_bytes((length.bit_length() + 7) // 8, "big")
    return bytes([0x80 | len(raw)]) + raw


def _der_tlv(tag, value):
    return bytes([tag]) + _der_len(len(value)) + value


def _der_int(value):
    raw = value.to_bytes(max(1, (value.bit_length() + 7) // 8), "big")
    if raw[0] & 0x80:
        raw = b"\x00" + raw
    return _der_tlv(0x02, raw)


def public_key_b64():
    """SubjectPublicKeyInfo (DER) из signing-key.pem сервера, base64.

    Ключ мог быть сгенерирован на сервере при установке (deploy.sh) —
    тогда его публичной части нет в сборке приложения, и бот публикует
    её в канал сообщением PGBADGES-PUBKEY:..., откуда клиент её берёт.
    """
    try:
        with open(srv.SIGNING_KEY_FILE, "r", encoding="utf-8") as fh:
            pem = "".join(line.strip() for line in fh if "-----" not in line)
        der = srv._b64.b64decode(pem)
        _tag, seq_bytes, _end = srv._der_read_tlv(der, 0)
        octet = next(v for t, v in srv._der_children(seq_bytes) if t == 0x04)
        _tag2, rsa_bytes, _end2 = srv._der_read_tlv(octet, 0)
        ints = [int.from_bytes(v, "big") for t, v in srv._der_children(rsa_bytes) if t == 0x02]
        n, e = ints[1], ints[2]
    except Exception as exc:
        log("public_key_b64 failed:", exc)
        return None
    rsa_pub = _der_tlv(0x30, _der_int(n) + _der_int(e))
    alg_id = _der_tlv(0x30, _der_tlv(0x06, bytes.fromhex("2a864886f70d010101")) + _der_tlv(0x05, b""))
    spki = _der_tlv(0x30, alg_id + _der_tlv(0x03, b"\x00" + rsa_pub))
    return srv._b64.b64encode(spki).decode("ascii")


class Bot:
    def __init__(self, token):
        self.token = token
        self.last_posted_ids = []
        self.last_pubkey_ids = []

    def api(self, method, payload=None, timeout=35):
        url = "%s/bot%s/%s" % (API_BASE, self.token, method)
        data = json.dumps(payload or {}).encode("utf-8")
        req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            parsed = json.loads(resp.read().decode("utf-8"))
        if not parsed.get("ok"):
            raise RuntimeError("%s failed: %s" % (method, parsed.get("description")))
        return parsed.get("result")

    def send(self, chat_id, text):
        for chunk in split_text(text, MAX_MESSAGE):
            try:
                self.api("sendMessage", {
                    "chat_id": chat_id,
                    "text": chunk,
                    "disable_web_page_preview": True,
                }, timeout=15)
            except Exception as e:
                log("send failed:", e)

    def publish(self):
        """Переопубликовать подписанный payload в канал. True при успехе."""
        with srv._lock:
            data = srv.load_data_locked()
            raw = srv.payload_bytes(data)
        sig = srv.signature_for(raw)
        if sig is None:
            log("publish: нет ключа подписи (signing-key.pem), публиковать нечего")
            return False
        channel = load_channel()
        messages = build_channel_messages(raw, sig)
        posted = []
        try:
            for text in messages:
                res = self.api("sendMessage", {
                    "chat_id": "@" + channel,
                    "text": text,
                    "disable_web_page_preview": True,
                }, timeout=15)
                posted.append(res["message_id"])
        except Exception as e:
            log("publish failed:", e)
            return False
        # Прибрать предыдущий набор (best effort, только память текущего запуска)
        for old_id in self.last_posted_ids:
            try:
                self.api("deleteMessage", {"chat_id": "@" + channel, "message_id": old_id}, timeout=10)
            except Exception:
                pass
        self.last_posted_ids = posted
        log("published to @%s: %d message(s), %d bytes" % (channel, len(posted), len(raw)))
        return True

    def publish_pubkey(self):
        """Опубликовать публичный ключ подписи в канал (PGBADGES-PUBKEY:...)."""
        b64 = public_key_b64()
        if not b64:
            log("publish_pubkey: нет ключа подписи (signing-key.pem)")
            return False
        channel = load_channel()
        try:
            res = self.api("sendMessage", {
                "chat_id": "@" + channel,
                "text": "PGBADGES-PUBKEY:" + b64,
                "disable_web_page_preview": True,
            }, timeout=15)
        except Exception as e:
            log("publish_pubkey failed:", e)
            return False
        for old_id in self.last_pubkey_ids:
            try:
                self.api("deleteMessage", {"chat_id": "@" + channel, "message_id": old_id}, timeout=10)
            except Exception:
                pass
        self.last_pubkey_ids = [res["message_id"]]
        log("published public key to @%s" % channel)
        return True


def split_text(text, size):
    if len(text) <= size:
        return [text]
    return [text[i:i + size] for i in range(0, len(text), size)]


def build_channel_messages(raw, signature):
    """payload bytes + подпись -> список текстов сообщений канала."""
    text = raw.decode("utf-8")
    single = text + "\nPGBADGES-SIG:" + signature
    if len(single) <= 3900:
        return [single]
    chunks = split_text(text, PART_SIZE)
    total = len(chunks)
    messages = []
    for i, chunk in enumerate(chunks, start=1):
        header = "PGBADGES-PART %d/%d" % (i, total)
        if i == 1:
            header += "\nPGBADGES-SIG:" + signature
        messages.append(header + "\n" + chunk)
    return messages


def profile_badges(data, uid):
    for p in data.get("profiles", []):
        if p.get("userId") == uid:
            return list(p.get("badges", []))
    return []


def upsert_profile(data, uid, badges):
    ts = srv.now_ms()
    profiles = data.setdefault("profiles", [])
    for p in profiles:
        if p.get("userId") == uid:
            p["badges"] = badges
            p["updatedAt"] = ts
            return
    profiles.append({"userId": uid, "badges": badges, "updatedAt": ts})
    data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != uid]


HELP_TEXT = (
    "Pengram Badges — управление бейджами.\n\n"
    "/grant <userId> <badge...> — добавить бейджи\n"
    "/set <userId> <badge...> — заменить список\n"
    "/revoke <userId> — снять все бейджи\n"
    "/show <userId> — бейджи пользователя\n"
    "/list — весь список\n"
    "/def <badgeId> <icon> <#RRGGBB> [#RRGGBB] — определение бейджа\n"
    "/deftext <badgeId> <TEXT> <#RRGGBB> [#RRGGBB] — текстовый бейдж\n"
    "/dropdef <badgeId> — удалить определение\n"
    "/publish — переопубликовать в канал\n"
    "/channel — канал публикации\n"
    "/id — ваш Telegram id\n\n"
    "Иконки: spark gem shield crown bolt"
)


def handle_command(bot, chat_id, user_id, text):
    parts = text.strip().split()
    if not parts:
        return
    cmd = parts[0].lower().lstrip("/").split("@")[0]
    args = parts[1:]
    is_admin = user_id in load_admins()

    if cmd in ("start", "help"):
        # Диплинк из приложения: badge_grant_<uid>_<badge> / badge_revoke_...
        if args and args[0].startswith("badge_"):
            parts = args[0].split("_")
            if len(parts) >= 4 and parts[1] in ("grant", "revoke"):
                if not is_admin:
                    bot.send(chat_id, "Нет доступа. Ваш id: %d" % user_id)
                    return
                try:
                    target_uid = int(parts[2])
                except ValueError:
                    bot.send(chat_id, "Битый userId в команде.")
                    return
                badge_id = "_".join(parts[3:])
                action = ""
                with srv._lock:
                    data = srv.load_data_locked()
                    if badge_id not in data.get("badges", {}):
                        bot.send(chat_id, "Нет такого бейджа: %s" % badge_id)
                        return
                    profiles = data.setdefault("profiles", [])
                    prof = next((p for p in profiles if p.get("userId") == target_uid), None)
                    if parts[1] == "grant":
                        if prof is None:
                            prof = {"userId": target_uid, "badges": [], "updatedAt": srv.now_ms()}
                            profiles.append(prof)
                        if badge_id not in prof.get("badges", []) and len(prof.get("badges", [])) < srv.MAX_BADGES_PER_USER:
                            prof.setdefault("badges", []).append(badge_id)
                        prof["updatedAt"] = srv.now_ms()
                        data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != target_uid]
                        srv.save_data_locked(data)
                        action = "выдан"
                    else:
                        if prof is None:
                            bot.send(chat_id, "У userId=%d нет бейджей." % target_uid)
                            return
                        prof["badges"] = [b for b in prof.get("badges", []) if b != badge_id]
                        prof["updatedAt"] = srv.now_ms()
                        if not prof["badges"] and not prof.get("title") and not prof.get("verified"):
                            profiles.remove(prof)
                            data.setdefault("deleted", []).append({"userId": target_uid, "updatedAt": srv.now_ms()})
                        srv.save_data_locked(data)
                        action = "снял"
                published = bot.publish()
                bot.send(chat_id, "OK: бейдж '%s' %s пользователю %d%s" % (badge_id, action, target_uid, "" if published else "\n(не опубликовано в канал!)"))
                return
        if is_admin:
            bot.send(chat_id, HELP_TEXT)
        else:
            bot.send(chat_id, "Ваш Telegram id: %d\n"
                              "Передайте его владельцу Pengram Badges — он добавит вас в админы бота "
                              "(файл bot.admins на сервере), и команды станут доступны." % user_id)
        return
    if cmd == "id":
        bot.send(chat_id, "Ваш Telegram id: %d" % user_id)
        return
    if not is_admin:
        bot.send(chat_id, "Нет доступа. Ваш id: %d" % user_id)
        return

    try:
        if cmd == "grant" and len(args) >= 2:
            uid = int(args[0])
            badges = args[1:]

            with srv._lock:
                data = srv.load_data_locked()
                unknown = [b for b in badges if b not in data.get("badges", {})]
                if unknown:
                    bot.send(chat_id, "Неизвестные бейджи: %s. Сначала создайте через /def." % ", ".join(unknown))
                    return
                merged = profile_badges(data, uid)
                for b in badges:
                    if b not in merged and len(merged) < srv.MAX_BADGES_PER_USER:
                        merged.append(b)
                upsert_profile(data, uid, merged)
                srv.save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: userId=%d бейджи: %s%s" % (uid, " ".join(merged), "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "set" and len(args) >= 2:
            uid = int(args[0])
            badges = args[1:srv.MAX_BADGES_PER_USER + 1]
            with srv._lock:
                data = srv.load_data_locked()
                unknown = [b for b in badges if b not in data.get("badges", {})]
                if unknown:
                    bot.send(chat_id, "Неизвестные бейджи: %s. Сначала создайте через /def." % ", ".join(unknown))
                    return
                upsert_profile(data, uid, badges)
                srv.save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: userId=%d бейджи: %s%s" % (uid, " ".join(badges), "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "revoke" and len(args) >= 1:
            uid = int(args[0])
            with srv._lock:
                data = srv.load_data_locked()
                before = len(data.get("profiles", []))
                data["profiles"] = [p for p in data.get("profiles", []) if p.get("userId") != uid]
                if len(data["profiles"]) != before:
                    data.setdefault("deleted", []).append({"userId": uid, "updatedAt": srv.now_ms()})
                    srv.save_data_locked(data)
                    changed = True
                else:
                    changed = False
            if changed:
                published = bot.publish()
                bot.send(chat_id, "OK: бейджи userId=%d сняты%s" % (uid, "" if published else "\n(не опубликовано в канал!)"))
            else:
                bot.send(chat_id, "У userId=%d бейджей не было." % uid)
        elif cmd == "show" and len(args) >= 1:
            uid = int(args[0])
            with srv._lock:
                data = srv.load_data_locked()
                badges = profile_badges(data, uid)
            bot.send(chat_id, "userId=%d: %s" % (uid, " ".join(badges) if badges else "(пусто)"))
        elif cmd == "list":
            with srv._lock:
                data = srv.load_data_locked()
                catalog = data.get("badges", {})
                lines = ["Бейджи (%d определений):" % len(catalog)]
                for bid in sorted(catalog):
                    d = catalog[bid]
                    lines.append("  %s — %s %s/%s" % (bid, d.get("icon", "?"), d.get("color", "?"), d.get("color2", "?")))
                profiles = [p for p in data.get("profiles", []) if p.get("badges")]
                lines.append("\nПрофили (%d):" % len(profiles))
                for p in profiles:
                    lines.append("  %d: %s" % (p["userId"], " ".join(p.get("badges", []))))
            bot.send(chat_id, "\n".join(lines))
        elif cmd == "def" and len(args) >= 3:
            bid, icon, color = args[0], args[1], args[2]
            color2 = args[3] if len(args) > 3 else color
            if icon not in srv.ICONS:
                bot.send(chat_id, "Неизвестная иконка '%s'. Доступны: %s" % (icon, ", ".join(sorted(srv.ICONS))))
                return
            if not srv.valid_color(color) or not srv.valid_color(color2):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            with srv._lock:
                data = srv.load_data_locked()
                data.setdefault("badges", {})[bid] = {"icon": icon, "color": color, "color2": color2}
                srv.save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: бейдж '%s' определён (%s %s/%s)%s" % (bid, icon, color, color2, "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "deftext" and len(args) >= 2:
            bid, textlbl = args[0], args[1].upper()
            color = args[2] if len(args) > 2 else "#7C5CFF"
            color2 = args[3] if len(args) > 3 else color
            if not (1 <= len(textlbl) <= 24):
                bot.send(chat_id, "Подпись текстового бейджа: 1..24 символа.")
                return
            if not srv.valid_color(color) or not srv.valid_color(color2):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            with srv._lock:
                data = srv.load_data_locked()
                data.setdefault("badges", {})[bid] = {"type": "text", "text": textlbl, "color": color, "color2": color2}
                srv.save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: текстовый бейдж '%s' (%s %s/%s)%s" % (bid, textlbl, color, color2, "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "dropdef" and len(args) >= 1:
            bid = args[0]
            with srv._lock:
                data = srv.load_data_locked()
                existed = bid in data.get("badges", {})
                data.get("badges", {}).pop(bid, None)
                ts = srv.now_ms()
                for p in data.get("profiles", []):
                    if bid in p.get("badges", []):
                        p["badges"] = [b for b in p["badges"] if b != bid]
                        p["updatedAt"] = ts
                srv.save_data_locked(data)
            if existed:
                published = bot.publish()
                bot.send(chat_id, "OK: определение '%s' удалено%s" % (bid, "" if published else "\n(не опубликовано в канал!)"))
            else:
                bot.send(chat_id, "Такого бейджа нет: %s" % bid)
        elif cmd == "publish":
            bot.publish_pubkey()
            bot.send(chat_id, "Опубликовано в @%s." % load_channel() if bot.publish() else "Не удалось опубликовать — проверьте логи бота и ключ подписи.")
        elif cmd == "channel":
            bot.send(chat_id, "Канал публикации: @%s" % load_channel())
        else:
            bot.send(chat_id, HELP_TEXT if is_admin else "Нет доступа. Ваш id: %d" % user_id)
    except ValueError:
        bot.send(chat_id, "Проверка аргументов: userId должен быть числом, бейджи — из списка /list.")
    except Exception as e:
        log("command error:", e)
        bot.send(chat_id, "Ошибка выполнения, подробности в логе сервера.")


def main():
    token = load_token()
    if not token:
        log("нет токена бота (%s или BADGES_BOT_TOKEN) — ожидание конфигурации" % TOKEN_FILE)
        while True:
            time.sleep(3600)
    bot = Bot(token)
    log("started, channel=@%s admins=%s" % (load_channel(), sorted(load_admins()) or "(пусто)"))
    # Первая публикация при старте — канал сразу содержит актуальный payload
    try:
        bot.publish_pubkey()
        bot.publish()
    except Exception as e:
        log("initial publish failed:", e)
    offset = 0
    delay = 1
    while True:
        try:
            updates = bot.api("getUpdates", {"offset": offset, "timeout": 30, "allowed_updates": ["message"]}, timeout=40)
            delay = 1
        except Exception as e:
            log("getUpdates error:", e)
            time.sleep(delay)
            delay = min(delay * 2, 60)
            continue
        for update in updates:
            offset = update["update_id"] + 1
            message = update.get("message")
            if not message:
                continue
            text = message.get("text") or ""
            chat_id = message.get("chat", {}).get("id")
            user_id = message.get("from", {}).get("id")
            if chat_id is None or user_id is None or not text:
                continue
            try:
                handle_command(bot, chat_id, user_id, text)
            except Exception as e:
                log("handle error:", e)


if __name__ == "__main__":
    main()
