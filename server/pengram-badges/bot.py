#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Pengram Badges Bot — вся система бейджей в одном процессе на VPS.

Выдача — через Telegram-бота: панель с кнопками (/panel или /start:
профиль по ID/@username/пересылке, выбор бейджей тумблерами, титул,
verified, каталог с пресетами цветов) + текстовые команды как запасной
путь + диплинки badge_grant_.../badge_revoke_... из приложения
(как в exteraGram).

Раздача клиентам — напрямую по HTTP с этого же VPS:
  GET /api/v1/profiles  -> подписанный payload (SHA256withRSA),
                           заголовки X-Pengram-Badges-Signature,
                           X-Pengram-Badges-PublicKey (ротация ключа:
                           клиент принимает ключ из заголовка, только
                           если им реально проверяется payload) и ETag.
Канала и проброшенных портов больше нет; нужен только входящий порт
18080 на VPS (или BADGES_PUBLIC_URL/load-balancer перед ним).

Данные: data.json рядом (при первом запуске — из badges.seed.json),
перезаписывается атомарно; правки вручную бот перечитает сам.
Приватный ключ подписи: signing-key.pem (генерирует deploy.sh).
Формат payload — контракт с PengramBadges.java.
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
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(HERE, "data.json")
SEED_FILE = os.path.join(HERE, "badges.seed.json")
SIGNING_KEY_FILE = os.path.join(HERE, "signing-key.pem")

TOKEN_FILE = os.path.join(HERE, "bot.token")
ADMINS_FILE = os.path.join(HERE, "bot.admins")
TG_API = "https://api.telegram.org"
MAX_MESSAGE = 3500

HOST = os.environ.get("BADGES_HOST", "0.0.0.0")
PORT = int(os.environ.get("BADGES_PORT", "18080"))
SIGNATURE_HEADER = "X-Pengram-Badges-Signature"
PUBKEY_HEADER = "X-Pengram-Badges-PublicKey"

ICONS = {"spark", "gem", "shield", "crown", "bolt", "star", "fire", "heart"}
ICON_ORDER = ["spark", "gem", "shield", "crown", "bolt", "star", "fire", "heart"]
COLOR_RE = re.compile(r"^#[0-9a-fA-F]{6}$")
MAX_BADGES_PER_USER = 8

# Пресеты цветов для кнопок: (имя, c1, c2, эмодзи-квадрат)
COLOR_PRESETS = [
    ("Фиолет", "#7C5CFF", "#38BDF8", "🟪"),
    ("Золото", "#FFD700", "#FF8A00", "🟨"),
    ("Рубин", "#FF3B5C", "#FF9F43", "🟥"),
    ("Изумруд", "#00C853", "#00B8D9", "🟩"),
    ("Океан", "#3B82F6", "#06B6D4", "🟦"),
    ("Пламя", "#FF7847", "#FF3D00", "🟧"),
    ("Графит", "#52525B", "#27272A", "⬛"),
    ("Неон", "#00FF9D", "#00E5FF", "🟩"),
]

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
# подделать ответ с чужого адреса/MITM невозможно даже при голом HTTP.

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
    """SubjectPublicKeyInfo (DER) из signing-key.pem, base64 (заголовок ротации)."""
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


# --- HTTP: прямая раздача payload клиентам -----------------------------------

class BadgesHandler(BaseHTTPRequestHandler):
    server_version = "PengramBadges/1.0"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass  # клиенты поллят по расписанию — лог на каждый запрос не нужен

    def _send(self, code, body=b"", headers=None):
        try:
            self.send_response(code)
            for k, v in (headers or {}).items():
                self.send_header(k, v)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            if body:
                self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def do_GET(self):
        path = self.path.split("?")[0]
        if path == "/health":
            self._send(200, b'{"ok": true}', {"Content-Type": "application/json"})
            return
        if path != "/api/v1/profiles":
            self._send(404)
            return
        with _lock:
            data = load_data_locked()
            raw = payload_bytes(data)
        sig = signature_for(raw)
        if sig is None:
            # Нет ключа подписи — честный 500: клиент покажет прошлый кэш,
            # а не применит неподписанное.
            self._send(500)
            return
        etag = etag_of(raw)
        if self.headers.get("If-None-Match") == etag:
            self._send(304, b"", {"ETag": etag})
            return
        headers = {
            "Content-Type": "application/json; charset=utf-8",
            "ETag": etag,
            SIGNATURE_HEADER: sig,
        }
        pub = public_key_b64()
        if pub:
            headers[PUBKEY_HEADER] = pub
        self._send(200, raw, headers)


def start_http():
    server = ThreadingHTTPServer((HOST, PORT), BadgesHandler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    log("http serving on %s:%d" % (HOST, PORT))
    return server


# --- мутации данных (один путь для команд и кнопок) --------------------------

def _profile(data, uid):
    return next((p for p in data.get("profiles", []) if p.get("userId") == uid), None)


def _ensure_profile(data, uid):
    prof = _profile(data, uid)
    if prof is None:
        prof = {"userId": uid, "badges": [], "updatedAt": now_ms()}
        data.setdefault("profiles", []).append(prof)
        data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != uid]
    return prof


def _prune_profile(data, prof):
    if not prof.get("badges") and not prof.get("title") and not prof.get("verified") and not prof.get("about"):
        data["profiles"].remove(prof)
        data.setdefault("deleted", []).append({"userId": prof["userId"], "updatedAt": now_ms()})


def profile_badges(data, uid):
    prof = _profile(data, uid)
    return list(prof.get("badges", [])) if prof else []


def grant_badges(uid, badges):
    """-> (ok, text). Добавить бейджи к имеющимся."""
    with _lock:
        data = load_data_locked()
        unknown = [b for b in badges if b not in data.get("badges", {})]
        if unknown:
            return False, "Неизвестные бейджи: %s. Сначала создайте через /def." % ", ".join(unknown)
        prof = _ensure_profile(data, uid)
        merged = list(prof.get("badges", []))
        for b in badges:
            if b not in merged and len(merged) < MAX_BADGES_PER_USER:
                merged.append(b)
        prof["badges"] = merged
        prof["updatedAt"] = now_ms()
        save_data_locked(data)
    return True, "OK: userId=%d бейджи: %s" % (uid, " ".join(merged) or "(пусто)")


def set_badges(uid, badges):
    """-> (ok, text). Заменить список полностью."""
    with _lock:
        data = load_data_locked()
        unknown = [b for b in badges if b not in data.get("badges", {})]
        if unknown:
            return False, "Неизвестные бейджи: %s. Сначала создайте через /def." % ", ".join(unknown)
        prof = _ensure_profile(data, uid)
        prof["badges"] = list(badges)
        prof["updatedAt"] = now_ms()
        save_data_locked(data)
    return True, "OK: userId=%d бейджи: %s" % (uid, " ".join(badges) or "(пусто)")


def toggle_badge(uid, bid):
    """-> (has_now | None, error | None). Для кнопочного пикера."""
    with _lock:
        data = load_data_locked()
        if bid not in data.get("badges", {}):
            return None, "Нет такого бейджа: %s" % bid
        prof = _ensure_profile(data, uid)
        badges = list(prof.get("badges", []))
        if bid in badges:
            badges.remove(bid)
            prof["badges"] = badges
            prof["updatedAt"] = now_ms()
            _prune_profile(data, prof)
            save_data_locked(data)
            return False, None
        if len(badges) >= MAX_BADGES_PER_USER:
            return None, "Лимит: максимум %d бейджей." % MAX_BADGES_PER_USER
        badges.append(bid)
        prof["badges"] = badges
        prof["updatedAt"] = now_ms()
        save_data_locked(data)
        return True, None


def revoke_profile(uid):
    """-> (changed, text). Снять профиль целиком."""
    with _lock:
        data = load_data_locked()
        prof = _profile(data, uid)
        if prof is None:
            return False, "У userId=%d бейджей не было." % uid
        data["profiles"].remove(prof)
        data.setdefault("deleted", []).append({"userId": uid, "updatedAt": now_ms()})
        save_data_locked(data)
    return True, "OK: бейджи userId=%d сняты" % uid


def set_title(uid, text, c1="", c2=""):
    """text == '-' или '' — снять титул."""
    with _lock:
        data = load_data_locked()
        prof = _ensure_profile(data, uid)
        if text in ("-", ""):
            prof.pop("title", None)
            prof.pop("titleColor", None)
            prof.pop("titleColor2", None)
            result = "OK: титул userId=%d снят" % uid
        else:
            prof["title"] = text
            if c1:
                prof["titleColor"] = c1
                prof["titleColor2"] = c2 or c1
            result = "OK: титул userId=%d установлен" % uid
        prof["updatedAt"] = now_ms()
        _prune_profile(data, prof)
        save_data_locked(data)
    return result


def set_verified(uid, on):
    with _lock:
        data = load_data_locked()
        prof = _ensure_profile(data, uid)
        if on:
            prof["verified"] = True
        else:
            prof.pop("verified", None)
        prof["updatedAt"] = now_ms()
        _prune_profile(data, prof)
        save_data_locked(data)
    return "OK: verified userId=%d %s" % (uid, "on" if on else "off")


def set_about(uid, text):
    with _lock:
        data = load_data_locked()
        prof = _ensure_profile(data, uid)
        if text in ("-", ""):
            prof.pop("about", None)
        else:
            prof["about"] = text[:200]
        prof["updatedAt"] = now_ms()
        _prune_profile(data, prof)
        save_data_locked(data)
    return "OK: описание userId=%d обновлено" % uid


def define_badge(bid, defn):
    with _lock:
        data = load_data_locked()
        data.setdefault("badges", {})[bid] = defn
        save_data_locked(data)
    return "OK: бейдж '%s' определён" % bid


def set_badge_colors(bid, c1, c2):
    with _lock:
        data = load_data_locked()
        defn = data.get("badges", {}).get(bid)
        if defn is None:
            return False, "Такого бейджа нет: %s" % bid
        defn["color"] = c1
        defn["color2"] = c2
        save_data_locked(data)
    return True, "OK: цвета '%s' обновлены" % bid


def drop_badge(bid):
    with _lock:
        data = load_data_locked()
        existed = bid in data.get("badges", {})
        if not existed:
            return False, "Такого бейджа нет: %s" % bid
        data.get("badges", {}).pop(bid, None)
        ts = now_ms()
        for p in data.get("profiles", []):
            if bid in p.get("badges", []):
                p["badges"] = [b for b in p["badges"] if b != bid]
                p["updatedAt"] = ts
        save_data_locked(data)
    return True, "OK: определение '%s' удалено" % bid


def profile_text(uid):
    with _lock:
        data = load_data_locked()
        prof = _profile(data, uid)
        if prof is None:
            return "👤 %d\n\n🎨 Бейджей пока нет" % uid
        lines = ["👤 %d" % uid, ""]
        badges = prof.get("badges", [])
        lines.append("🎨 Бейджи: %s" % (" ".join(badges) if badges else "—"))
        if prof.get("title"):
            lines.append("🏷 Титул: %s" % prof["title"])
        if prof.get("verified"):
            lines.append("✅ Verified: да")
        if prof.get("about"):
            lines.append("📝 О себе: %s" % prof["about"])
        return "\n".join(lines)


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


# --- Telegram Bot API ---------------------------------------------------------

class Bot:
    def __init__(self, token):
        self.token = token

    def api(self, method, payload=None, timeout=35):
        url = "%s/bot%s/%s" % (TG_API, self.token, method)
        data = json.dumps(payload or {}).encode("utf-8")
        req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            parsed = json.loads(resp.read().decode("utf-8"))
        if not parsed.get("ok"):
            raise RuntimeError("%s failed: %s" % (method, parsed.get("description")))
        return parsed.get("result")

    def send(self, chat_id, text, keyboard=None):
        for chunk in split_text(text, MAX_MESSAGE):
            payload = {
                "chat_id": chat_id,
                "text": chunk,
                "disable_web_page_preview": True,
            }
            if keyboard and chunk == text:
                payload["reply_markup"] = {"inline_keyboard": keyboard}
            try:
                self.api("sendMessage", payload, timeout=15)
            except Exception as e:
                log("send failed:", e)

    def edit(self, chat_id, message_id, text, keyboard=None):
        payload = {
            "chat_id": chat_id,
            "message_id": message_id,
            "text": text[:3900],
            "disable_web_page_preview": True,
        }
        if keyboard:
            payload["reply_markup"] = {"inline_keyboard": keyboard}
        try:
            self.api("editMessageText", payload, timeout=15)
        except Exception as e:
            log("edit failed:", e)

    def answer(self, callback_id, text=None):
        try:
            payload = {"callback_query_id": callback_id}
            if text:
                payload["text"] = text
            self.api("answerCallbackQuery", payload, timeout=10)
        except Exception as e:
            log("answerCallback failed:", e)


def split_text(text, size):
    if len(text) <= size:
        return [text]
    return [text[i:i + size] for i in range(0, len(text), size)]


def btn(text, data):
    return {"text": text, "callback_data": data}


# --- панель на кнопках (состояния по chat_id) ---------------------------------

STATES = {}


def panel_view():
    with _lock:
        data = load_data_locked()
        defs = len(data.get("badges", {}))
        profiles = [p for p in data.get("profiles", [])
                    if p.get("badges") or p.get("title") or p.get("verified") or p.get("about")]
        recent = sorted(profiles, key=lambda p: p.get("updatedAt", 0), reverse=True)[:3]
        key_ok = _load_signing_key() is not None
    text = ("🎛 Панель бейджей\n\n"
            "🎨 В каталоге: %d\n"
            "👥 С бейджами: %d\n"
            "🔑 Сервер: %s" % (defs, len(profiles),
                               "🟢 работает" if key_ok else "🔴 НЕТ КЛЮЧА ПОДПИСИ!"))
    keyboard = [
        [btn("👤 Профиль", "b:uid"), btn("🎨 Каталог", "b:cat")],
        [btn("➕ Новый бейдж", "b:new"), btn("🖥 Сервер", "b:status")],
    ]
    for p in recent:
        keyboard.append([btn("🕐 %d · %d бейдж(а)" % (p["userId"], len(p.get("badges", []))),
                             "b:prof:%d" % p["userId"])])
    return text, keyboard


def status_text():
    with _lock:
        data = load_data_locked()
        profiles = [p for p in data.get("profiles", []) if p.get("badges") or p.get("title") or p.get("verified")]
        key_ok = _load_signing_key() is not None
    return ("🖥 Сервер бейджей\n\n"
            "🔑 Ключ подписи: %s\n"
            "🎨 Бейджей в каталоге: %d\n"
            "👥 Профилей с бейджами: %d" % (
                "есть" if key_ok else "НЕТ — смотрите лог сервера",
                len(data.get("badges", {})), len(profiles)))


def profile_view(uid):
    text = profile_text(uid)
    with _lock:
        data = load_data_locked()
        prof = _profile(data, uid)
        has_verified = bool(prof and prof.get("verified"))
    keyboard = [
        [btn("🎨 Бейджи", "b:pick:%d" % uid), btn("✅ Verified: %s" % ("вкл" if has_verified else "выкл"), "b:ver:%d" % uid)],
        [btn("✏️ Титул", "b:title:%d" % uid), btn("📝 О себе", "b:about:%d" % uid)],
        [btn("🧹 Снять всё", "b:revoke:%d" % uid)],
        [btn("⬅️ Панель", "b:home")],
    ]
    return text, keyboard


def picker_view(uid):
    with _lock:
        data = load_data_locked()
        catalog = sorted(data.get("badges", {}).keys())
        have = set(profile_badges(data, uid))
    text = ("🎨 Бейджи · %d\nВыдано: %d из %d. Нажимай, чтобы выдать или снять:"
            % (uid, len(have), MAX_BADGES_PER_USER))
    keyboard = []
    for i in range(0, len(catalog), 2):
        row = []
        for bid in catalog[i:i + 2]:
            mark = "✅" if bid in have else "➕"
            row.append(btn("%s %s" % (mark, bid), "b:tg:%d:%s" % (uid, bid)))
        keyboard.append(row)
    keyboard.append([btn("⬅️ К профилю", "b:prof:%d" % uid)])
    return text, keyboard


def catalog_view():
    with _lock:
        data = load_data_locked()
        defs = data.get("badges", {})
    lines = ["🎨 Каталог бейджей (%d):" % len(defs)]
    keyboard = []
    for bid in sorted(defs):
        d = defs[bid]
        label = d.get("text") or d.get("icon") or "?"
        lines.append("• %s — %s %s/%s" % (bid, label, d.get("color", "?"), d.get("color2", "?")))
        keyboard.append([btn("⚙️ %s (%s)" % (bid, label), "b:def:%s" % bid)])
    keyboard.append([btn("➕ Новый бейдж", "b:new"), btn("⬅️ Панель", "b:home")])
    return "\n".join(lines), keyboard


def def_view(bid):
    with _lock:
        data = load_data_locked()
        defn = data.get("badges", {}).get(bid)
    if defn is None:
        return "Такого бейджа нет: %s" % bid, [[btn("⬅️ Каталог", "b:cat")]]
    label = defn.get("text") or defn.get("icon") or "?"
    text = ("Бейдж '%s'\nТип: %s\nЦвета: %s / %s" % (
        bid, label, defn.get("color", "?"), defn.get("color2", "?")))
    if defn.get("name"):
        text += "\nИмя: %s" % defn["name"]
    keyboard = preset_keyboard("b:defc:%s:" % bid)
    keyboard.append([btn("🎨 Свой цвет (hex)", "b:defcustom:%s" % bid), btn("🗑 Удалить", "b:defdel:%s" % bid)])
    keyboard.append([btn("⬅️ Каталог", "b:cat")])
    return text, keyboard


def preset_keyboard(prefix):
    rows = []
    for i in range(0, len(COLOR_PRESETS), 4):
        row = []
        for j in range(i, min(i + 4, len(COLOR_PRESETS))):
            name, c1, c2, emoji = COLOR_PRESETS[j]
            row.append(btn("%s %s" % (emoji, name), "%s%d" % (prefix, j)))
        rows.append(row)
    return rows


def title_color_view(uid, title_text):
    text = "Титул «%s» для %d.\nВыбери цвет (или без своего — от первого бейджа):" % (title_text, uid)
    keyboard = preset_keyboard("b:titlec:%d:" % uid)
    keyboard.append([btn("🎨 Свой цвет (hex)", "b:titlecustom:%d" % uid)])
    keyboard.append([btn("Без цвета", "b:titlec:%d:-1" % uid)])
    keyboard.append([btn("⬅️ Профиль", "b:prof:%d" % uid)])
    return text, keyboard


def resolve_uid(bot, message):
    """ID/юзернейм/пересылка -> числовой id или None."""
    fwd = message.get("forward_from")
    if fwd and fwd.get("id"):
        return int(fwd["id"])
    text = (message.get("text") or "").strip()
    if not text:
        return None
    try:
        return int(text)
    except ValueError:
        pass
    if text.startswith("@"):
        try:
            chat = bot.api("getChat", {"chat_id": text}, timeout=15)
            return int(chat["id"])
        except Exception as e:
            log("getChat failed:", e)
    return None


def handle_callback(bot, cb):
    cb_id = cb.get("id")
    data = cb.get("data") or ""
    user_id = (cb.get("from") or {}).get("id")
    message = cb.get("message") or {}
    chat_id = (message.get("chat") or {}).get("id")
    msg_id = message.get("message_id")
    if chat_id is None or user_id is None:
        bot.answer(cb_id)
        return
    if user_id not in load_admins():
        bot.answer(cb_id, "Нет доступа. Ваш id: %d" % user_id)
        return
    parts = data.split(":")
    action = parts[1] if len(parts) > 1 else ""

    def show(text, keyboard, toast=None):
        bot.edit(chat_id, msg_id, text, keyboard)
        bot.answer(cb_id, toast)

    try:
        if action == "home":
            STATES.pop(chat_id, None)
            text, kb = panel_view()
            show(text, kb, "Панель")
        elif action == "status":
            show(status_text(), [[btn("⬅️ Панель", "b:home")]], "Статус")
        elif action == "uid":
            STATES[chat_id] = {"step": "uid"}
            show("👤 Пришли ID, @username или перешли сообщение пользователя:",
                 [[btn("✖️ Отмена", "b:home")]], "Жду ID…")
        elif action == "prof" and len(parts) >= 3:
            uid = int(parts[2])
            text, kb = profile_view(uid)
            show(text, kb)
        elif action == "pick" and len(parts) >= 3:
            uid = int(parts[2])
            text, kb = picker_view(uid)
            show(text, kb)
        elif action == "tg" and len(parts) >= 4:
            uid = int(parts[2])
            bid = ":".join(parts[3:])
            has_now, err = toggle_badge(uid, bid)
            if err:
                bot.answer(cb_id, err)
                return
            text, kb = picker_view(uid)
            show(text, kb, "%s %s" % (bid, "выдан" if has_now else "снят"))
        elif action == "ver" and len(parts) >= 3:
            uid = int(parts[2])
            with _lock:
                prof = _profile(load_data_locked(), uid)
                now_on = not (prof and prof.get("verified"))
            set_verified(uid, now_on)
            text, kb = profile_view(uid)
            show(text, kb, "Verified %s" % ("on" if now_on else "off"))
        elif action == "title" and len(parts) >= 3:
            uid = int(parts[2])
            STATES[chat_id] = {"step": "title_text", "uid": uid}
            show("✏️ Пришли текст титула (или «-», чтобы снять):",
                 [[btn("✖️ Отмена", "b:home")]], "Жду текст…")
        elif action == "titlec" and len(parts) >= 4:
            uid = int(parts[2])
            idx = int(parts[3])
            state = STATES.get(chat_id, {})
            title_text = state.get("text", "")
            if idx < 0:
                set_title(uid, title_text)
            else:
                _name, c1, c2, _emoji = COLOR_PRESETS[idx]
                set_title(uid, title_text, c1, c2)
            STATES.pop(chat_id, None)
            text, kb = profile_view(uid)
            show(text, kb, "Титул обновлён")
        elif action == "titlecustom" and len(parts) >= 3:
            uid = int(parts[2])
            state = STATES.get(chat_id, {})
            STATES[chat_id] = {"step": "title_color", "uid": uid, "text": state.get("text", "")}
            show("Пришли цвета hex через пробел: #RRGGBB #RRGGBB (второй можно пропустить):",
                 [[btn("✖️ Отмена", "b:home")]], "Жду цвета…")
        elif action == "about" and len(parts) >= 3:
            uid = int(parts[2])
            STATES[chat_id] = {"step": "about", "uid": uid}
            show("📝 Пришли текст «о себе» (или «-», чтобы убрать):",
                 [[btn("✖️ Отмена", "b:home")]], "Жду текст…")
        elif action == "revoke" and len(parts) >= 3:
            uid = int(parts[2])
            kb = [[btn("🧹 Точно снять всё", "b:revokeyes:%d" % uid)],
                  [btn("⬅️ Назад", "b:prof:%d" % uid)]]
            show("Снять все бейджи, титул и verified у %d?" % uid, kb)
        elif action == "revokeyes" and len(parts) >= 3:
            uid = int(parts[2])
            _changed, text = revoke_profile(uid)
            ptext, kb = profile_view(uid)
            show(ptext, kb, text)
        elif action == "cat":
            text, kb = catalog_view()
            show(text, kb)
        elif action == "def" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            text, kb = def_view(bid)
            show(text, kb)
        elif action == "defc" and len(parts) >= 4:
            bid = ":".join(parts[2:-1])
            idx = int(parts[-1])
            _name, c1, c2, _emoji = COLOR_PRESETS[idx]
            ok, text = set_badge_colors(bid, c1, c2)
            if not ok:
                bot.answer(cb_id, text)
                return
            vtext, kb = def_view(bid)
            show(vtext, kb, "Цвета обновлены")
        elif action == "defcustom" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            STATES[chat_id] = {"step": "def_color", "id": bid}
            show("Пришли цвета hex через пробел: #RRGGBB #RRGGBB (второй можно пропустить):",
                 [[btn("✖️ Отмена", "b:home")]], "Жду цвета…")
        elif action == "defdel" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            kb = [[btn("🗑 Точно удалить", "b:defdelyes:%s" % bid)],
                  [btn("⬅️ Назад", "b:def:%s" % bid)]]
            show("Удалить определение '%s'? Бейдж снимется у всех носителей." % bid, kb)
        elif action == "defdelyes" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            _ok, text = drop_badge(bid)
            vtext, kb = catalog_view()
            show(vtext, kb, text)
        elif action == "new":
            STATES[chat_id] = {"step": "def_id"}
            show("➕ Новый бейдж · шаг 1 из 3\nПришли его id (латиница, без пробелов, напр. vip):",
                 [[btn("✖️ Отмена", "b:home")]], "Жду id…")
        elif action == "icon" and len(parts) >= 3:
            icon = parts[2]
            state = STATES.get(chat_id, {})
            bid = state.get("id")
            if not bid:
                bot.answer(cb_id, "Сначала пришли id бейджа кнопкой «Новый бейдж».")
                return
            if icon == "text":
                STATES[chat_id] = {"step": "def_label", "id": bid}
                show("Пришли надпись бейджа (напр. VIP):",
                     [[btn("✖️ Отмена", "b:home")]], "Жду надпись…")
            else:
                state.update({"icon": icon})
                STATES[chat_id] = state
                kb = preset_keyboard("b:preset:")
                kb.append([btn("🎨 Свой цвет (hex)", "b:custom")])
                kb.append([btn("✖️ Отмена", "b:home")])
                show("➕ Новый бейдж · шаг 3 из 3\nБейдж '%s' (%s)\nВыбери цвет:" % (bid, icon), kb)
        elif action == "preset" and len(parts) >= 3:
            idx = int(parts[2])
            _name, c1, c2, _emoji = COLOR_PRESETS[idx]
            finish_wizard(bot, chat_id, msg_id, cb_id, c1, c2)
        elif action == "custom":
            state = STATES.get(chat_id, {})
            state["step"] = "def_color"
            STATES[chat_id] = state
            show("Пришли цвета hex через пробел: #RRGGBB #RRGGBB (второй можно пропустить):",
                 [[btn("✖️ Отмена", "b:home")]], "Жду цвета…")
        else:
            bot.answer(cb_id, "Не понял кнопку.")
    except Exception as e:
        log("callback error:", e)
        bot.answer(cb_id, "Ошибка, смотрите лог сервера.")


def finish_wizard(bot, chat_id, msg_id, cb_id, c1, c2):
    state = STATES.pop(chat_id, {})
    bid = state.get("id")
    if not bid:
        bot.answer(cb_id, "Мастер создания прерван.")
        return
    icon = state.get("icon", "spark")
    if icon == "text":
        defn = {"type": "text", "text": state.get("label", bid.upper()), "color": c1, "color2": c2}
    else:
        defn = {"icon": icon, "color": c1, "color2": c2}
    define_badge(bid, defn)
    text, kb = def_view(bid)
    if msg_id:
        bot.edit(chat_id, msg_id, text, kb)
    else:
        bot.send(chat_id, "Бейдж '%s' создан." % bid, kb)
    if cb_id:
        bot.answer(cb_id, "Бейдж '%s' создан" % bid)


def icon_picker_view(bid):
    text = "➕ Новый бейдж · шаг 2 из 3\nБейдж '%s'\nВыбери иконку:" % bid
    keyboard = []
    for i in range(0, len(ICON_ORDER), 4):
        row = [btn(ic, "b:icon:%s" % ic) for ic in ICON_ORDER[i:i + 4]]
        keyboard.append(row)
    keyboard.append([btn("ABC Текстовый", "b:icon:text")])
    keyboard.append([btn("✖️ Отмена", "b:home")])
    return text, keyboard


def route_state_message(bot, chat_id, user_id, message):
    """True — сообщение поглощено состоянием кнопочного флоу."""
    if user_id not in load_admins():
        return False
    text = message.get("text") or ""
    if text.startswith("/"):
        STATES.pop(chat_id, None)
        return False
    state = STATES.get(chat_id)
    if not state:
        return False
    step = state.get("step")
    try:
        if step == "uid":
            uid = resolve_uid(bot, message)
            if uid is None:
                bot.send(chat_id, "Не смог понять ID. Пришли число, @username или перешли сообщение. Отмена: /panel")
                return True
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            bot.send(chat_id, vtext, kb)
            return True
        if step == "title_text":
            uid = state["uid"]
            value = text.strip()
            if value == "-":
                set_title(uid, "-")
                STATES.pop(chat_id, None)
                vtext, kb = profile_view(uid)
                bot.send(chat_id, "Титул снят.", kb)
                return True
            state.update({"step": "title_pick", "text": value})
            STATES[chat_id] = state
            vtext, kb = title_color_view(uid, value)
            bot.send(chat_id, vtext, kb)
            return True
        if step == "title_color":
            colors = parse_colors(text)
            if colors is None:
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB [#RRGGBB]. Попробуй ещё раз или /panel.")
                return True
            uid = state["uid"]
            set_title(uid, state.get("text", ""), colors[0], colors[1])
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            bot.send(chat_id, "Титул обновлён.", kb)
            return True
        if step == "about":
            uid = state["uid"]
            set_about(uid, text.strip())
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            bot.send(chat_id, "Описание обновлено.", kb)
            return True
        if step == "def_id":
            bid = text.strip().lower()
            if not re.fullmatch(r"[a-z0-9_-]{1,32}", bid):
                bot.send(chat_id, "Id — латиница/цифры/_/-, без пробелов. Попробуй ещё раз или /panel.")
                return True
            with _lock:
                exists = bid in load_data_locked().get("badges", {})
            if exists:
                bot.send(chat_id, "Бейдж '%s' уже есть. Пришли другой id или /panel." % bid)
                return True
            STATES[chat_id] = {"step": "def_icon", "id": bid}
            vtext, kb = icon_picker_view(bid)
            bot.send(chat_id, vtext, kb)
            return True
        if step == "def_label":
            label = text.strip().upper()
            if not (1 <= len(label) <= 24):
                bot.send(chat_id, "Надпись должна быть 1..24 символа. Попробуй ещё раз или /panel.")
                return True
            state.update({"step": "def_pick", "label": label, "icon": "text"})
            STATES[chat_id] = state
            kb = preset_keyboard("b:preset:")
            kb.append([btn("🎨 Свой цвет (hex)", "b:custom")])
            kb.append([btn("✖️ Отмена", "b:home")])
            bot.send(chat_id, "➕ Новый бейдж · шаг 3 из 3\nБейдж '%s' (текст)\nВыбери цвет:" % state["id"], kb)
            return True
        if step == "def_color":
            colors = parse_colors(text)
            if colors is None:
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB [#RRGGBB]. Попробуй ещё раз или /panel.")
                return True
            if state.get("step") == "def_color" and "id" in state and "icon" not in state and "label" not in state:
                # кастомные цвета существующего бейджа из его карточки
                bid = state["id"]
                ok, msg_text = set_badge_colors(bid, colors[0], colors[1])
                STATES.pop(chat_id, None)
                vtext, kb = def_view(bid)
                bot.send(chat_id, msg_text, kb)
                return True
            # мастер создания нового бейджа
            STATES[chat_id] = state
            finish_wizard(bot, chat_id, None, None, colors[0], colors[1])
            return True
    except Exception as e:
        log("state route error:", e)
        bot.send(chat_id, "Ошибка, смотрите лог сервера. /panel — заново.")
        STATES.pop(chat_id, None)
        return True
    return False


def parse_colors(text):
    parts = text.strip().split()
    if not parts or not valid_color(parts[0]):
        return None
    c1 = parts[0]
    c2 = parts[1] if len(parts) > 1 else c1
    if not valid_color(c2):
        return None
    return c1, c2


HELP_TEXT = (
    "Pengram Badges — управление бейджами.\n\n"
    "Панель с кнопками: /panel\n\n"
    "Команды (можно и текстом):\n"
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
    "/status — адрес API и счётчики\n"
    "/id — ваш Telegram id\n\n"
    "Иконки: spark gem shield crown bolt star fire heart"
)


def handle_command(bot, chat_id, user_id, text):
    parts = text.strip().split()
    if not parts:
        return
    cmd = parts[0].lower().lstrip("/").split("@")[0]
    args = parts[1:]
    is_admin = user_id in load_admins()

    if cmd in ("start", "help", "panel"):
        # Диплинк из приложения: badge_grant_<uid>_<badge> / badge_revoke_...
        if args and args[0].startswith("badge_"):
            dparts = args[0].split("_")
            if len(dparts) >= 4 and dparts[1] in ("grant", "revoke"):
                if not is_admin:
                    bot.send(chat_id, "Нет доступа. Ваш id: %d" % user_id)
                    return
                try:
                    target_uid = int(dparts[2])
                except ValueError:
                    bot.send(chat_id, "Битый userId в команде.")
                    return
                badge_id = "_".join(dparts[3:])
                if dparts[1] == "grant":
                    ok, msg_text = grant_badges(target_uid, [badge_id])
                    if ok:
                        msg_text = "OK: бейдж '%s' выдан пользователю %d" % (badge_id, target_uid)
                else:
                    with _lock:
                        data = load_data_locked()
                        prof = _profile(data, target_uid)
                        if prof is None:
                            bot.send(chat_id, "У userId=%d нет бейджей." % target_uid)
                            return
                        if badge_id not in data.get("badges", {}):
                            bot.send(chat_id, "Нет такого бейджа: %s" % badge_id)
                            return
                        prof["badges"] = [b for b in prof.get("badges", []) if b != badge_id]
                        prof["updatedAt"] = now_ms()
                        _prune_profile(data, prof)
                        save_data_locked(data)
                    msg_text = "OK: бейдж '%s' снят у пользователя %d" % (badge_id, target_uid)
                bot.send(chat_id, msg_text)
                return
        if is_admin:
            if cmd == "help":
                bot.send(chat_id, HELP_TEXT)
            else:
                vtext, kb = panel_view()
                bot.send(chat_id, vtext, kb)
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
            _ok, msg_text = grant_badges(int(args[0]), args[1:])
            bot.send(chat_id, msg_text)
        elif cmd == "set" and len(args) >= 2:
            _ok, msg_text = set_badges(int(args[0]), args[1:MAX_BADGES_PER_USER + 1])
            bot.send(chat_id, msg_text)
        elif cmd == "revoke" and len(args) >= 1:
            _changed, msg_text = revoke_profile(int(args[0]))
            bot.send(chat_id, msg_text)
        elif cmd == "show" and len(args) >= 1:
            bot.send(chat_id, profile_text(int(args[0])))
        elif cmd == "list":
            with _lock:
                data = load_data_locked()
                catalog = data.get("badges", {})
                lines = ["Бейджи (%d определений):" % len(catalog)]
                for bid in sorted(catalog):
                    d = catalog[bid]
                    lines.append("  %s — %s %s/%s" % (bid, d.get("text") or d.get("icon", "?"), d.get("color", "?"), d.get("color2", "?")))
                profiles = [p for p in data.get("profiles", []) if p.get("badges")]
                lines.append("\nПрофили (%d):" % len(profiles))
                for p in profiles:
                    lines.append("  %d: %s" % (p["userId"], " ".join(p.get("badges", []))))
            bot.send(chat_id, "\n".join(lines))
        elif cmd == "def" and len(args) >= 3:
            bid, icon, color = args[0], args[1], args[2]
            color2 = args[3] if len(args) > 3 else color
            if icon not in ICONS:
                bot.send(chat_id, "Неизвестная иконка '%s'. Доступны: %s" % (icon, ", ".join(ICON_ORDER)))
                return
            if not valid_color(color) or not valid_color(color2):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            define_badge(bid, {"icon": icon, "color": color, "color2": color2})
            bot.send(chat_id, "OK: бейдж '%s' определён (%s %s/%s)" % (bid, icon, color, color2))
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
            define_badge(bid, {"type": "text", "text": textlbl, "color": color, "color2": color2})
            bot.send(chat_id, "OK: текстовый бейдж '%s' (%s %s/%s)" % (bid, textlbl, color, color2))
        elif cmd == "title" and len(args) >= 2:
            uid = int(args[0])
            color = args[2] if len(args) > 2 else ""
            color2 = args[3] if len(args) > 3 else color
            if color and (not valid_color(color) or not valid_color(color2)):
                bot.send(chat_id, "Цвета должны быть в формате #RRGGBB.")
                return
            bot.send(chat_id, set_title(uid, args[1], color, color2))
        elif cmd == "verified" and len(args) >= 2:
            uid = int(args[0])
            state = args[1].lower()
            if state not in ("on", "off"):
                bot.send(chat_id, "Нужно on или off.")
                return
            bot.send(chat_id, set_verified(uid, state == "on"))
        elif cmd == "dropdef" and len(args) >= 1:
            _ok, msg_text = drop_badge(args[0])
            bot.send(chat_id, msg_text)
        elif cmd in ("status", "publish"):
            bot.send(chat_id, status_text())
        else:
            bot.send(chat_id, HELP_TEXT if is_admin else "Нет доступа. Ваш id: %d" % user_id)
    except ValueError:
        bot.send(chat_id, "Проверка аргументов: userId должен быть числом, бейджи — из списка /list.")
    except Exception as e:
        log("command error:", e)
        bot.send(chat_id, "Ошибка выполнения, подробности в логе сервера.")


def main():
    # HTTP раздаёт бейджи сразу (даже пока бот не настроен токеном)
    start_http()
    token = load_token()
    if not token:
        log("нет токена бота (%s или BADGES_BOT_TOKEN) — ожидание конфигурации" % TOKEN_FILE)
        while True:
            time.sleep(3600)
    bot = Bot(token)
    log("started, admins=%s" % (sorted(load_admins()) or "(пусто)"))
    offset = 0
    delay = 1
    while True:
        try:
            updates = bot.api("getUpdates", {"offset": offset, "timeout": 30,
                                             "allowed_updates": ["message", "callback_query"]}, timeout=40)
            delay = 1
        except Exception as e:
            log("getUpdates error:", e)
            time.sleep(delay)
            delay = min(delay * 2, 60)
            continue
        for update in updates:
            offset = update["update_id"] + 1
            callback = update.get("callback_query")
            if callback:
                try:
                    handle_callback(bot, callback)
                except Exception as e:
                    log("callback handle error:", e)
                continue
            message = update.get("message")
            if not message:
                continue
            text = message.get("text") or ""
            chat_id = message.get("chat", {}).get("id")
            user_id = message.get("from", {}).get("id")
            if chat_id is None or user_id is None:
                continue
            try:
                if not text and not message.get("forward_from"):
                    continue
                if route_state_message(bot, chat_id, user_id, message):
                    continue
                if text:
                    handle_command(bot, chat_id, user_id, text)
            except Exception as e:
                log("handle error:", e)


if __name__ == "__main__":
    main()
