#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Pengram Badges Bot — вся система бейджей в одном процессе.

Выдача — только через этого бота (команды в личном чате + диплинки
badge_grant_.../badge_revoke_... из приложения, как в exteraGram).
Раздача клиентам — подписанный payload в публичном канале: бот VPS сам
ходит в Telegram (long polling), входящих портов и HTTP-сервера нет.
Клиент читает канал через своё MTProto-соединение и сверяет подпись
fail-closed (PengramBadges.fetchFromChannel).

Команды (только админы из bot.admins / BADGES_ADMIN_IDS):
  /grant <userId> <badgeId...>   добавить бейджи
  /set <userId> <badgeId...>     заменить список
  /revoke <userId>               снять все
  /show <userId>                 что у пользователя
  /list                          весь список
  /def <badgeId> <icon> <#c1> [#c2]   новое определение бейджа
  /deftext <badgeId> <TEXT> <#c1> [#c2]  текстовый бейдж
  /title <userId> <текст|-> [#c1] [#c2]  титул у имени
  /verified <userId> on|off      verified-печать (только админам payload)
  /dropdef <badgeId>             удалить определение
  /publish                       переопубликовать в канал
  /channel                       показать канал публикации
  /id                            ваш Telegram id
  /help                          справка

Каждое изменение мгновенно перепубликовывается: сначала сообщение
PGBADGES-PUBKEY:<публичный ключ> (ротация: клиент принимает новый
ключ, только если им реально проверяется текущий payload), затем
подписанный payload — одним сообщением или частями "PGBADGES-PART i/N"
(подпись в части 1). Старые сообщения текущего запуска удаляются,
канал остаётся чистым.

Данные: data.json рядом (при первом запуске — из badges.seed.json),
перезаписывается атомарно, админ может править файл вручную — бот
перечитает при изменении mtime. Приватный ключ подписи:
signing-key.pem (генерирует deploy.sh, в git не хранится).
Формат payload и публикаций — контракт с PengramBadges.java.
"""

import base64
import hashlib
import json
import os
import re
import sys
import threading
import time
import urllib.error
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(HERE, "data.json")
SEED_FILE = os.path.join(HERE, "badges.seed.json")
SIGNING_KEY_FILE = os.path.join(HERE, "signing-key.pem")

TOKEN_FILE = os.path.join(HERE, "bot.token")
ADMINS_FILE = os.path.join(HERE, "bot.admins")
CHANNEL_FILE = os.path.join(HERE, "bot.channel")
API_BASE = "https://api.telegram.org"
MAX_MESSAGE = 3500
PART_SIZE = 3000

ICONS = {"spark", "gem", "shield", "crown", "bolt", "star"}
COLOR_RE = re.compile(r"^#[0-9a-fA-F]{6}$")
MAX_BADGES_PER_USER = 8

_lock = threading.Lock()
_data = None
_data_mtime = 0.0


def log(*args):
    sys.stdout.write("[pengram-badges-bot] " + " ".join(str(a) for a in args) + "\n")
    sys.stdout.flush()


def now_ms():
    return int(time.time() * 1000)


# --- данные -------------------------------------------------------------------

def load_data_locked():
    """Перечитать data.json, если он изменился на диске (админ мог поправить вручную)."""
    global _data, _data_mtime
    try:
        mt = os.path.getmtime(DATA_FILE)
    except OSError:
        mt = 0.0
    if _data is not None and mt == _data_mtime:
        return _data
    src = DATA_FILE if os.path.exists(DATA_FILE) else SEED_FILE
    with open(src, "r", encoding="utf-8") as fh:
        _data = json.load(fh)
    _data.setdefault("version", 1)
    _data.setdefault("updatedAt", now_ms())
    _data.setdefault("badges", {})
    _data.setdefault("profiles", [])
    _data.setdefault("deleted", [])
    _data_mtime = mt
    return _data


def save_data_locked(data):
    global _data_mtime
    data["updatedAt"] = now_ms()
    tmp = DATA_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=1, sort_keys=False)
        fh.write("\n")
    os.replace(tmp, DATA_FILE)
    _data_mtime = os.path.getmtime(DATA_FILE)


def public_payload(data):
    # verified-печать — только админам payload (престиж одного человека)
    admin_ids = {int(x) for x in data.get("admins", [])}
    profiles = []
    for p in data.get("profiles", []):
        if not (p.get("badges") or p.get("title") or p.get("verified") or p.get("about")):
            continue
        entry = {"userId": p["userId"], "badges": list(p.get("badges", []))}
        if p.get("title"):
            entry["title"] = p["title"]
            if p.get("titleColor"):
                entry["titleColor"] = p["titleColor"]
            if p.get("titleColor2"):
                entry["titleColor2"] = p["titleColor2"]
        if p.get("verified") and int(p.get("userId", 0)) in admin_ids:
            entry["verified"] = True
        if p.get("about"):
            entry["about"] = p["about"]
        profiles.append(entry)
    return {
        "version": data.get("version", 1),
        "updatedAt": data.get("updatedAt", 0),
        "badges": data.get("badges", {}),
        "profiles": profiles,
        "admins": [int(x) for x in data.get("admins", [])],
        "bot": data.get("bot", "") or "",
    }


def payload_bytes(data):
    return json.dumps(
        public_payload(data), ensure_ascii=False, separators=(",", ":"), sort_keys=True
    ).encode("utf-8")


def etag_of(raw):
    return '"' + hashlib.sha256(raw).hexdigest() + '"'


def valid_color(v):
    return isinstance(v, str) and COLOR_RE.match(v) is not None


# --- RSA-подпись payload (SHA256withRSA, PKCS#1 v1.5, чистый stdlib) -------
# Приватный ключ живёт только на сервере (signing-key.pem). Клиент вшит
# публичным ключом и отклоняет payload без валидной подписи (fail-closed):
# подделать публикацию без приватного ключа невозможно.

_SHA256_DIGESTINFO = bytes.fromhex("3031300d060960864801650304020105000420")
_signing_key = None            # (n, d, klen) или None, если ключа нет
_signing_key_mtime = 0.0
_signature_cache = {}          # etag -> подпись base64 (подпись дорогая — кэшируем)


def _der_read_len(data, i):
    first = data[i]
    i += 1
    if first < 0x80:
        return first, i
    count = first & 0x7F
    value = 0
    for _ in range(count):
        value = (value << 8) | data[i]
        i += 1
    return value, i


def _der_read_tlv(data, i):
    tag = data[i]
    length, j = _der_read_len(data, i + 1)
    return tag, data[j:j + length], j + length


def _der_children(data):
    out = []
    i = 0
    while i < len(data):
        tag, value, i = _der_read_tlv(data, i)
        out.append((tag, value))
    return out


def _load_signing_key():
    global _signing_key, _signing_key_mtime
    try:
        mt = os.path.getmtime(SIGNING_KEY_FILE)
    except OSError:
        if _signing_key is not None:
            log("signing-key.pem пропал, подписи отключены")
        _signing_key = None
        return None
    if _signing_key is not None and mt == _signing_key_mtime:
        return _signing_key
    with open(SIGNING_KEY_FILE, "r", encoding="utf-8") as fh:
        pem = "".join(line.strip() for line in fh if "-----" not in line)
    der = base64.b64decode(pem)
    # PKCS#8: SEQUENCE { version, algId, privateKey OCTET STRING(PKCS#1) }
    _tag, seq_bytes, _end = _der_read_tlv(der, 0)
    octet = next(v for t, v in _der_children(seq_bytes) if t == 0x04)
    _tag2, rsa_bytes, _end2 = _der_read_tlv(octet, 0)
    ints = [int.from_bytes(v, "big") for t, v in _der_children(rsa_bytes) if t == 0x02]
    n, d = ints[1], ints[3]
    _signing_key = (n, d, (n.bit_length() + 7) // 8)
    _signing_key_mtime = mt
    _signature_cache.clear()
    log("signing key loaded")
    return _signing_key


def sign_payload(raw):
    """SHA256withRSA подпись по байтам payload, base64. None — нет ключа."""
    key = _load_signing_key()
    if key is None:
        return None
    n, d, klen = key
    t = _SHA256_DIGESTINFO + hashlib.sha256(raw).digest()
    em = b"\x00\x01" + b"\xff" * (klen - len(t) - 3) + b"\x00" + t
    sig = pow(int.from_bytes(em, "big"), d, n).to_bytes(klen, "big")
    return base64.b64encode(sig).decode("ascii")


def signature_for(raw):
    etag = etag_of(raw)
    with _lock:
        cached = _signature_cache.get(etag)
    if cached is not None:
        return cached
    sig = sign_payload(raw)
    if sig is not None:
        with _lock:
            _signature_cache.clear()
            _signature_cache[etag] = sig
    return sig


# --- конфигурация бота ------------------------------------------------------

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


# --- публичный ключ (DER-запись, для PGBADGES-PUBKEY) -------------------------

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
    """SubjectPublicKeyInfo (DER) из signing-key.pem, base64.

    Ключ мог быть сгенерирован на сервере при установке (deploy.sh) —
    тогда его публичной части нет в сборке приложения, и бот публикует
    её в канал сообщением PGBADGES-PUBKEY:..., откуда клиент её берёт.
    """
    try:
        with open(SIGNING_KEY_FILE, "r", encoding="utf-8") as fh:
            pem = "".join(line.strip() for line in fh if "-----" not in line)
        der = base64.b64decode(pem)
        _tag, seq_bytes, _end = _der_read_tlv(der, 0)
        octet = next(v for t, v in _der_children(seq_bytes) if t == 0x04)
        _tag2, rsa_bytes, _end2 = _der_read_tlv(octet, 0)
        ints = [int.from_bytes(v, "big") for t, v in _der_children(rsa_bytes) if t == 0x02]
        n, e = ints[1], ints[2]
    except Exception as exc:
        log("public_key_b64 failed:", exc)
        return None
    rsa_pub = _der_tlv(0x30, _der_int(n) + _der_int(e))
    alg_id = _der_tlv(0x30, _der_tlv(0x06, bytes.fromhex("2a864886f70d010101")) + _der_tlv(0x05, b""))
    spki = _der_tlv(0x30, alg_id + _der_tlv(0x03, b"\x00" + rsa_pub))
    return base64.b64encode(spki).decode("ascii")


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
        """Публичный ключ + подписанный payload в канал. True при успехе."""
        with _lock:
            data = load_data_locked()
            raw = payload_bytes(data)
        sig = signature_for(raw)
        if sig is None:
            log("publish: нет ключа подписи (signing-key.pem), публиковать нечего")
            return False
        channel = load_channel()
        # Сначала публичный ключ: клиент примет его только если им реально
        # проверяется payload ниже (ротация ключа при потере старой пары).
        self.publish_pubkey()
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
    ts = now_ms()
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
    "/title <userId> <текст|-> [#RRGGBB] [#RRGGBB] — титул у имени\n"
    "/verified <userId> on|off — verified-печать (только админам payload)\n"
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
                with _lock:
                    data = load_data_locked()
                    if badge_id not in data.get("badges", {}):
                        bot.send(chat_id, "Нет такого бейджа: %s" % badge_id)
                        return
                    profiles = data.setdefault("profiles", [])
                    prof = next((p for p in profiles if p.get("userId") == target_uid), None)
                    if parts[1] == "grant":
                        if prof is None:
                            prof = {"userId": target_uid, "badges": [], "updatedAt": now_ms()}
                            profiles.append(prof)
                        if badge_id not in prof.get("badges", []) and len(prof.get("badges", [])) < MAX_BADGES_PER_USER:
                            prof.setdefault("badges", []).append(badge_id)
                        prof["updatedAt"] = now_ms()
                        data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != target_uid]
                        save_data_locked(data)
                        action = "выдан"
                    else:
                        if prof is None:
                            bot.send(chat_id, "У userId=%d нет бейджей." % target_uid)
                            return
                        prof["badges"] = [b for b in prof.get("badges", []) if b != badge_id]
                        prof["updatedAt"] = now_ms()
                        if not prof["badges"] and not prof.get("title") and not prof.get("verified"):
                            profiles.remove(prof)
                            data.setdefault("deleted", []).append({"userId": target_uid, "updatedAt": now_ms()})
                        save_data_locked(data)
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

            with _lock:
                data = load_data_locked()
                unknown = [b for b in badges if b not in data.get("badges", {})]
                if unknown:
                    bot.send(chat_id, "Неизвестные бейджи: %s. Сначала создайте через /def." % ", ".join(unknown))
                    return
                merged = profile_badges(data, uid)
                for b in badges:
                    if b not in merged and len(merged) < MAX_BADGES_PER_USER:
                        merged.append(b)
                upsert_profile(data, uid, merged)
                save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: userId=%d бейджи: %s%s" % (uid, " ".join(merged), "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "set" and len(args) >= 2:
            uid = int(args[0])
            badges = args[1:MAX_BADGES_PER_USER + 1]
            with _lock:
                data = load_data_locked()
                unknown = [b for b in badges if b not in data.get("badges", {})]
                if unknown:
                    bot.send(chat_id, "Неизвестные бейджи: %s. Сначала создайте через /def." % ", ".join(unknown))
                    return
                upsert_profile(data, uid, badges)
                save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: userId=%d бейджи: %s%s" % (uid, " ".join(badges), "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "revoke" and len(args) >= 1:
            uid = int(args[0])
            with _lock:
                data = load_data_locked()
                before = len(data.get("profiles", []))
                data["profiles"] = [p for p in data.get("profiles", []) if p.get("userId") != uid]
                if len(data["profiles"]) != before:
                    data.setdefault("deleted", []).append({"userId": uid, "updatedAt": now_ms()})
                    save_data_locked(data)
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
            with _lock:
                data = load_data_locked()
                badges = profile_badges(data, uid)
            bot.send(chat_id, "userId=%d: %s" % (uid, " ".join(badges) if badges else "(пусто)"))
        elif cmd == "list":
            with _lock:
                data = load_data_locked()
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
            if icon not in ICONS:
                bot.send(chat_id, "Неизвестная иконка '%s'. Доступны: %s" % (icon, ", ".join(sorted(ICONS))))
                return
            if not valid_color(color) or not valid_color(color2):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            with _lock:
                data = load_data_locked()
                data.setdefault("badges", {})[bid] = {"icon": icon, "color": color, "color2": color2}
                save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: бейдж '%s' определён (%s %s/%s)%s" % (bid, icon, color, color2, "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "deftext" and len(args) >= 2:
            bid, textlbl = args[0], args[1].upper()
            color = args[2] if len(args) > 2 else "#7C5CFF"
            color2 = args[3] if len(args) > 3 else color
            if not (1 <= len(textlbl) <= 24):
                bot.send(chat_id, "Подпись текстового бейджа: 1..24 символа.")
                return
            if not valid_color(color) or not valid_color(color2):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            with _lock:
                data = load_data_locked()
                data.setdefault("badges", {})[bid] = {"type": "text", "text": textlbl, "color": color, "color2": color2}
                save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: текстовый бейдж '%s' (%s %s/%s)%s" % (bid, textlbl, color, color2, "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "title" and len(args) >= 2:
            uid = int(args[0])
            textlbl = args[1]
            color = args[2] if len(args) > 2 else ""
            color2 = args[3] if len(args) > 3 else color
            if color and (not valid_color(color) or not valid_color(color2)):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            with _lock:
                data = load_data_locked()
                profiles = data.setdefault("profiles", [])
                prof = next((p for p in profiles if p.get("userId") == uid), None)
                if prof is None:
                    prof = {"userId": uid, "badges": [], "updatedAt": now_ms()}
                    profiles.append(prof)
                    data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != uid]
                if textlbl == "-":
                    prof.pop("title", None)
                    prof.pop("titleColor", None)
                    prof.pop("titleColor2", None)
                else:
                    prof["title"] = textlbl
                    if color:
                        prof["titleColor"] = color
                        prof["titleColor2"] = color2
                prof["updatedAt"] = now_ms()
                save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: титул userId=%d %s%s" % (uid, "снят" if textlbl == "-" else "установлен", "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "verified" and len(args) >= 2:
            uid = int(args[0])
            state = args[1].lower()
            if state not in ("on", "off"):
                bot.send(chat_id, "Нужно on или off.")
                return
            with _lock:
                data = load_data_locked()
                profiles = data.setdefault("profiles", [])
                prof = next((p for p in profiles if p.get("userId") == uid), None)
                if prof is None:
                    prof = {"userId": uid, "badges": [], "updatedAt": now_ms()}
                    profiles.append(prof)
                    data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != uid]
                if state == "on":
                    prof["verified"] = True
                else:
                    prof.pop("verified", None)
                prof["updatedAt"] = now_ms()
                save_data_locked(data)
            published = bot.publish()
            bot.send(chat_id, "OK: verified userId=%d %s%s" % (uid, state, "" if published else "\n(не опубликовано в канал!)"))
        elif cmd == "dropdef" and len(args) >= 1:
            bid = args[0]
            with _lock:
                data = load_data_locked()
                existed = bid in data.get("badges", {})
                data.get("badges", {}).pop(bid, None)
                ts = now_ms()
                for p in data.get("profiles", []):
                    if bid in p.get("badges", []):
                        p["badges"] = [b for b in p["badges"] if b != bid]
                        p["updatedAt"] = ts
                save_data_locked(data)
            if existed:
                published = bot.publish()
                bot.send(chat_id, "OK: определение '%s' удалено%s" % (bid, "" if published else "\n(не опубликовано в канал!)"))
            else:
                bot.send(chat_id, "Такого бейджа нет: %s" % bid)
        elif cmd == "publish":
            if bot.publish():
                bot.send(chat_id, "Опубликовано в @%s." % load_channel())
            else:
                bot.send(chat_id, "Не удалось опубликовать — проверьте логи бота и ключ подписи.")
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
