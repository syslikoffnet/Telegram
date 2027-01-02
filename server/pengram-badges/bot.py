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
STICKERS_DIR = os.path.join(HERE, "stickers")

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
ICON_EMOJI = {"spark": "✨", "gem": "💎", "shield": "🛡️", "crown": "👑",
              "bolt": "⚡", "star": "⭐", "fire": "🔥", "heart": "❤️"}
ICON_RU = {"spark": "Искра", "gem": "Кристалл", "shield": "Щит", "crown": "Корона",
           "bolt": "Молния", "star": "Звезда", "fire": "Огонь", "heart": "Сердце"}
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


def code_stamp():
    """Когда этот bot.py попал на сервер — в /status видно, что код свежий
    (а не старый процесс, который deploy забыл перезапустить)."""
    try:
        return time.strftime("%d.%m %H:%M", time.localtime(os.path.getmtime(__file__)))
    except OSError:
        return "?"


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
        if p.get("peerType"):
            entry["peerType"] = p["peerType"]
        if p.get("peerTitle"):
            entry["peerTitle"] = p["peerTitle"]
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
        if p.get("title") and p.get("titleTapText"):
            entry["titleTapText"] = p["titleTapText"]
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

    def _serve_sticker(self, name):
        # name — только имя файла из определения бейджа ("sticker"), без пути.
        if not name or ".." in name or not re.fullmatch(r"[A-Za-z0-9_.\-]+", name):
            self._send(404)
            return
        try:
            with open(os.path.join(STICKERS_DIR, name), "rb") as fh:
                body = fh.read()
        except OSError:
            self._send(404)
            return
        if name.endswith(".webp"):
            ctype = "image/webp"
        elif name.endswith(".png"):
            ctype = "image/png"
        elif name.endswith(".webm"):
            ctype = "video/webm"
        elif name.endswith(".tgs"):
            ctype = "application/gzip"
        else:
            ctype = "image/jpeg"
        etag = etag_of(body)
        if self.headers.get("If-None-Match") == etag:
            self._send(304, b"", {"ETag": etag})
            return
        self._send(200, body, {"Content-Type": ctype, "ETag": etag,
                               "Cache-Control": "public, max-age=3600"})

    def do_GET(self):
        path = self.path.split("?")[0]
        if path == "/health":
            self._send(200, b'{"ok": true}', {"Content-Type": "application/json"})
            return
        if path.startswith("/api/v1/stickers/"):
            self._serve_sticker(path[len("/api/v1/stickers/"):])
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


# --- подписи пиров (юзер/чат/канал) и бейджей --------------------------------

PEER_ICONS = {"user": "👤", "group": "👥", "channel": "📢"}


def peer_kind(uid):
    """Тип пира по Bot API id: юзер (+), обычная группа (-id),
    супергруппа/канал (-100...). Только для подписей: метаданные из
    resolve (peerType в профиле) перекрывают эту эвристику."""
    if uid > 0:
        return "user"
    if uid <= -100_000_000_000:
        return "channel"
    return "group"


def peer_label(uid, prof=None):
    """Короткая подпись пира: эмодзи + название, если знаем, иначе эмодзи + id."""
    kind = (prof or {}).get("peerType") or peer_kind(uid)
    title = (prof or {}).get("peerTitle") or ""
    icon = PEER_ICONS.get(kind, "👤")
    if title:
        return "%s %s" % (icon, title)
    return "%s %d" % (icon, uid)


def remember_peer(uid, kind="", title=""):
    """Сохранить тип/название пира в профиле (подписи в панели)."""
    if not kind and not title:
        return
    with _lock:
        data = load_data_locked()
        prof = _ensure_profile(data, uid)
        if kind:
            prof["peerType"] = kind
        if title:
            prof["peerTitle"] = title[:80]
        prof["updatedAt"] = now_ms()
        save_data_locked(data)


def badge_emoji(defn):
    defn = defn or {}
    if defn.get("sticker"):
        return "🖼"
    if defn.get("type") == "text":
        return "🏷️"
    return ICON_EMOJI.get(defn.get("icon", ""), "🎨")


def _plural(n, forms):
    """forms = (1, 2–4, 5+): _plural(3, ("бейдж", "бейджа", "бейджей"))."""
    if 11 <= n % 100 <= 14:
        return forms[2]
    if n % 10 == 1:
        return forms[0]
    if 2 <= n % 10 <= 4:
        return forms[1]
    return forms[2]


def badge_label(bid, defn=None):
    """Человеческая подпись бейджа: эмодзи + имя (или надпись/id)."""
    defn = defn or {}
    name = defn.get("name") or defn.get("text") or bid
    return "%s %s" % (badge_emoji(defn), name)


def badge_def(bid):
    with _lock:
        return dict(load_data_locked().get("badges", {}).get(bid, {}))


def badge_holders(data, bid):
    return [p for p in data.get("profiles", []) if bid in p.get("badges", [])]


def profile_badges(data, uid):
    prof = _profile(data, uid)
    return list(prof.get("badges", [])) if prof else []


def grant_badges(uid, badges):
    """-> (ok, text). Добавить бейджи к имеющимся."""
    with _lock:
        data = load_data_locked()
        unknown = [b for b in badges if b not in data.get("badges", {})]
        if unknown:
            return False, "Нет в каталоге: %s. Сначала создай бейдж в каталоге." % ", ".join(unknown)
        prof = _ensure_profile(data, uid)
        merged = list(prof.get("badges", []))
        for b in badges:
            if b not in merged and len(merged) < MAX_BADGES_PER_USER:
                merged.append(b)
        prof["badges"] = merged
        prof["updatedAt"] = now_ms()
        save_data_locked(data)
        labels = ", ".join(badge_label(b, data.get("badges", {}).get(b)) for b in merged)
        who = peer_label(uid, prof)
    return True, "✅ %s\n🎨 %s" % (who, labels or "—")


def set_badges(uid, badges):
    """-> (ok, text). Заменить список полностью."""
    with _lock:
        data = load_data_locked()
        unknown = [b for b in badges if b not in data.get("badges", {})]
        if unknown:
            return False, "Нет в каталоге: %s. Сначала создай бейдж в каталоге." % ", ".join(unknown)
        prof = _ensure_profile(data, uid)
        prof["badges"] = list(badges)
        prof["updatedAt"] = now_ms()
        save_data_locked(data)
        labels = ", ".join(badge_label(b, data.get("badges", {}).get(b)) for b in badges)
        who = peer_label(uid, prof)
    return True, "✅ %s\n🎨 %s" % (who, labels or "—")


def toggle_badge(uid, bid):
    """-> (has_now | None, error | None). Для кнопочного пикера."""
    with _lock:
        data = load_data_locked()
        if bid not in data.get("badges", {}):
            return None, "Бейджа «%s» нет в каталоге." % bid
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
            return None, "У %s уже %d бейджей — это максимум." % (peer_label(uid, prof), MAX_BADGES_PER_USER)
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
            return False, "У %s ничего не было." % peer_label(uid)
        data["profiles"].remove(prof)
        data.setdefault("deleted", []).append({"userId": uid, "updatedAt": now_ms()})
        save_data_locked(data)
    return True, "✅ У %s всё снято." % peer_label(uid)


def set_title(uid, text, c1="", c2=""):
    """text == '-' или '' — снять титул."""
    with _lock:
        data = load_data_locked()
        prof = _ensure_profile(data, uid)
        if text in ("-", ""):
            prof.pop("title", None)
            prof.pop("titleColor", None)
            prof.pop("titleColor2", None)
            prof.pop("titleTapText", None)
            result = "🏷 Титул снят: %s" % peer_label(uid, prof)
        else:
            prof["title"] = text
            if c1:
                prof["titleColor"] = c1
                prof["titleColor2"] = c2 or c1
            result = "🏷 Титул для %s: «%s»" % (peer_label(uid, prof), text)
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
    return ("✅ Галочка выдана: %s" if on else "Галочка снята: %s") % peer_label(uid, prof)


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
    return ("📝 «О себе» убрано: %s" if text in ("-", "") else "📝 «О себе» обновлено: %s") % peer_label(uid, prof)


def define_badge(bid, defn):
    with _lock:
        data = load_data_locked()
        data.setdefault("badges", {})[bid] = defn
        save_data_locked(data)
    return "✅ Бейдж готов: %s" % badge_label(bid, defn)


def set_badge_colors(bid, c1, c2):
    with _lock:
        data = load_data_locked()
        defn = data.get("badges", {}).get(bid)
        if defn is None:
            return False, "Бейджа «%s» нет в каталоге." % bid
        defn["color"] = c1
        defn["color2"] = c2
        save_data_locked(data)
    return True, "🎨 Цвета обновлены: %s" % badge_label(bid, defn)


def set_badge_tap(bid, mode):
    with _lock:
        data = load_data_locked()
        defn = data.get("badges", {}).get(bid)
        if defn is None:
            return False, "Бейджа «%s» нет в каталоге." % bid
        if mode == "text":
            defn["tap"] = "text"
        else:
            defn.pop("tap", None)
        save_data_locked(data)
    return True, "👆 %s: по тапу — %s" % (badge_label(bid, defn), "текст" if mode == "text" else "окно снизу")


def set_badge_tap_text(bid, text):
    with _lock:
        data = load_data_locked()
        defn = data.get("badges", {}).get(bid)
        if defn is None:
            return False, "Бейджа «%s» нет в каталоге." % bid
        if text in ("-", ""):
            defn.pop("tapText", None)
            result = "💬 Свой текст по тапу убран: %s" % badge_label(bid, defn)
        else:
            defn["tapText"] = text[:200]
            defn["tap"] = "text"
            result = "💬 Текст по тапу сохранён: %s" % badge_label(bid, defn)
        save_data_locked(data)
    return True, result


def set_title_tap(uid, text):
    with _lock:
        data = load_data_locked()
        prof = _ensure_profile(data, uid)
        if text in ("-", ""):
            prof.pop("titleTapText", None)
            result = "💬 Текст по тапу титула убран: %s" % peer_label(uid, prof)
        else:
            prof["titleTapText"] = text[:200]
            result = "💬 Текст по тапу титула сохранён: %s" % peer_label(uid, prof)
        prof["updatedAt"] = now_ms()
        _prune_profile(data, prof)
        save_data_locked(data)
    return result


def drop_badge(bid):
    with _lock:
        data = load_data_locked()
        existed = bid in data.get("badges", {})
        if not existed:
            return False, "Бейджа «%s» нет в каталоге." % bid
        label = badge_label(bid, data.get("badges", {}).get(bid))
        data.get("badges", {}).pop(bid, None)
        ts = now_ms()
        for p in data.get("profiles", []):
            if bid in p.get("badges", []):
                p["badges"] = [b for b in p["badges"] if b != bid]
                p["updatedAt"] = ts
        save_data_locked(data)
    return True, "🗑 Бейдж удалён: %s" % label


def profile_text(uid):
    with _lock:
        data = load_data_locked()
        prof = _profile(data, uid)
        defs = data.get("badges", {})
        if prof is None:
            return ("%s %d\n\n🎨 Бейджей пока нет.\nНажми «Бейджи» ниже, чтобы выдать 👇"
                    % (PEER_ICONS[peer_kind(uid)], uid))
        lines = [peer_label(uid, prof), ""]
        badges = prof.get("badges", [])
        if badges:
            lines.append("🎨 Бейджи: %s" % ", ".join(badge_label(b, defs.get(b, {})) for b in badges))
        else:
            lines.append("🎨 Бейджи: пока нет")
        if prof.get("title"):
            lines.append("🏷 Титул: %s" % prof["title"])
            if prof.get("titleTapText"):
                lines.append("💬 По тапу на титул: %s" % prof["titleTapText"])
        if prof.get("verified"):
            lines.append("✅ Галочка verified")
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
        last_id = None
        for chunk in split_text(text, MAX_MESSAGE):
            payload = {
                "chat_id": chat_id,
                "text": chunk,
                "disable_web_page_preview": True,
            }
            if keyboard and chunk == text:
                payload["reply_markup"] = {"inline_keyboard": keyboard}
            try:
                res = self.api("sendMessage", payload, timeout=15)
                if isinstance(res, dict):
                    last_id = res.get("message_id")
            except Exception as e:
                log("send failed:", e)
        return last_id

    def edit(self, chat_id, message_id, text, keyboard=None):
        """True — сообщение на экране (или было таким же), False — править нельзя."""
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
            return True
        except Exception as e:
            if "not modified" in str(e):
                return True
            log("edit failed:", e)
            return False

    def action(self, chat_id, what="typing"):
        try:
            self.api("sendChatAction", {"chat_id": chat_id, "action": what}, timeout=5)
        except Exception:
            pass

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
    text = ("🎛 Pengram Badges\n\n"
            "🎨 В каталоге: %d %s\n"
            "👥 Профилей: %d" % (defs, _plural(defs, ("бейдж", "бейджа", "бейджей")), len(profiles)))
    if not key_ok:
        text += "\n\n🔴 Бейджи не раздаются клиентам: нет ключа подписи. Подробности — кнопка «Сервер»."
    keyboard = [
        [btn("👤 Профиль", "b:uid"), btn("🎨 Каталог", "b:cat")],
        [btn("➕ Новый бейдж", "b:new"), btn("🖥 Сервер", "b:status")],
    ]
    for p in recent:
        nb = len(p.get("badges", []))
        keyboard.append([btn("%s · %d %s" % (peer_label(p["userId"], p)[:36], nb, _plural(nb, ("бейдж", "бейджа", "бейджей"))),
                             "b:prof:%d" % p["userId"])])
    return text, keyboard


def status_text():
    with _lock:
        data = load_data_locked()
        profiles = [p for p in data.get("profiles", []) if p.get("badges") or p.get("title") or p.get("verified") or p.get("about")]
        kinds = {"user": 0, "group": 0, "channel": 0}
        for p in profiles:
            kinds[(p.get("peerType") or peer_kind(p["userId"]))] += 1
        key_ok = _load_signing_key() is not None
    ndefs = len(data.get("badges", {}))
    text = ("🖥 Сервер Pengram Badges\n\n"
            "%s\n"
            "🎨 Бейджей в каталоге: %d %s\n"
            "👥 Профилей: %d" % (
                "🟢 Работает, бейджи раздаются клиентам" if key_ok
                else "🔴 Не раздаёт бейджи: нет ключа подписи (signing-key.pem). Клиенты видят старые данные.",
                ndefs, _plural(ndefs, ("бейдж", "бейджа", "бейджей")), len(profiles)))
    if kinds["group"] or kinds["channel"]:
        text += ("\n👤 Юзеры: %d · 👥 Чаты: %d · 📢 Каналы: %d"
                 % (kinds["user"], kinds["group"], kinds["channel"]))
    text += "\n🕐 Код бота обновлён: %s" % code_stamp()
    return text


def profile_view(uid):
    text = profile_text(uid)
    with _lock:
        data = load_data_locked()
        prof = _profile(data, uid)
        has_verified = bool(prof and prof.get("verified"))
    kind = (prof or {}).get("peerType") or peer_kind(uid)
    keyboard = [[btn("🎨 Бейджи", "b:pick:%d" % uid)]]
    if kind == "user":
        keyboard[0].append(btn("✅ Галочка" if has_verified else "➕ Галочка", "b:ver:%d" % uid))
    keyboard.append([btn("✏️ Титул", "b:title:%d" % uid), btn("📝 О себе", "b:about:%d" % uid)])
    if prof and prof.get("title"):
        keyboard.append([btn("💬 Текст по тапу", "b:titletap:%d" % uid)])
    keyboard.append([btn("🧹 Снять всё", "b:revoke:%d" % uid)])
    keyboard.append([btn("⬅️ Панель", "b:home")])
    return text, keyboard


def picker_view(uid):
    with _lock:
        data = load_data_locked()
        defs = data.get("badges", {})
        catalog = sorted(defs.keys())
        prof = _profile(data, uid)
        have = set(profile_badges(data, uid))
    if not catalog:
        text = ("🎨 Бейджи · %s\n\nВ каталоге пока пусто.\nСоздай первый бейдж — кнопка ниже 👇" % peer_label(uid, prof))
    else:
        text = ("🎨 Бейджи · %s\nВыдано: %d из %d. Нажми, чтобы выдать или снять:"
                % (peer_label(uid, prof), len(have), MAX_BADGES_PER_USER))
    keyboard = []
    for i in range(0, len(catalog), 2):
        row = []
        for bid in catalog[i:i + 2]:
            mark = "✅" if bid in have else "➕"
            row.append(btn("%s %s" % (mark, badge_label(bid, defs.get(bid))), "b:tg:%d:%s" % (uid, bid)))
        keyboard.append(row)
    if not catalog:
        keyboard.append([btn("➕ Создать бейдж", "b:new")])
    keyboard.append([btn("⬅️ К профилю", "b:prof:%d" % uid)])
    return text, keyboard


def catalog_view():
    with _lock:
        data = load_data_locked()
        defs = data.get("badges", {})
        profiles = data.get("profiles", [])
    lines = ["🎨 Каталог — %d %s:" % (len(defs), _plural(len(defs), ("бейдж", "бейджа", "бейджей")))]
    if not defs:
        lines.append("Пока пусто. Нажми «➕ Новый бейдж» ниже.")
    keyboard = []
    for bid in sorted(defs):
        d = defs[bid]
        holders = sum(1 for p in profiles if bid in p.get("badges", []))
        if d.get("desc"):
            desc = " — " + d["desc"]
        elif d.get("sticker"):
            desc = " · стикер"
        elif d.get("type") == "text":
            desc = " · надпись «%s»" % d.get("text", "?")
        else:
            desc = ""
        lines.append("%s%s · выдано: %d" % (badge_label(bid, d), desc, holders))
        keyboard.append([btn("⚙️ %s" % badge_label(bid, d), "b:def:%s" % bid)])
    keyboard.append([btn("➕ Новый бейдж", "b:new"), btn("⬅️ Панель", "b:home")])
    return "\n".join(lines), keyboard


def def_view(bid):
    with _lock:
        data = load_data_locked()
        defn = data.get("badges", {}).get(bid)
        holders = badge_holders(data, bid) if defn else []
    if defn is None:
        return "Бейджа «%s» нет в каталоге." % bid, [[btn("⬅️ Каталог", "b:cat")]]
    lines = [badge_label(bid, defn)]
    if _looks_like_peer_ref(bid):
        lines.append("\n⚠️ Похоже, это запись про юзера/чат, а не бейдж. Если создал случайно — удали кнопкой ниже.")
    if defn.get("desc"):
        lines.append("Что это: %s" % defn["desc"])
    if defn.get("type") == "text":
        lines.append("Надпись: «%s»" % defn.get("text", "?"))
    elif defn.get("sticker"):
        lines.append("Картинка: стикер 🖼")
    lines.append("")
    lines.append("Выдано: %d" % len(holders))
    tap_mode = defn.get("tap") or "sheet"
    if tap_mode == "text":
        tap_line = "👆 По тапу: просто текст"
        if defn.get("tapText"):
            tap_line += " — «%s»" % defn["tapText"]
        lines.append(tap_line)
    else:
        lines.append("👆 По тапу: окно снизу")
    if holders:
        names = ", ".join(peer_label(p["userId"], p) for p in holders[:6])
        if len(holders) > 6:
            names += " …и ещё %d" % (len(holders) - 6)
        lines.append("Носители: %s" % names)
    text = "\n".join(lines)
    keyboard = [[btn("👆 Тап: %s" % ("текст" if tap_mode == "text" else "окно снизу"), "b:deftap:%s" % bid),
                 btn("💬 Текст по тапу", "b:deftaptext:%s" % bid)]]
    keyboard += preset_keyboard("b:defc:%s:" % bid)
    m = re.fullmatch(r"(-?\d{5,})", bid or "")
    if m:
        keyboard.append([btn("👤 Открыть профиль", "b:prof:%s" % m.group(1))])
    keyboard.append([btn("🎨 Свои цвета", "b:defcustom:%s" % bid), btn("🗑 Удалить", "b:defdel:%s" % bid)])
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
    with _lock:
        prof = _profile(load_data_locked(), uid)
    text = "🏷 Титул «%s» для %s\nВыбери цвет:" % (title_text, peer_label(uid, prof))
    keyboard = preset_keyboard("b:titlec:%d:" % uid)
    keyboard.append([btn("🎨 Свои цвета", "b:titlecustom:%d" % uid)])
    keyboard.append([btn("Без цвета", "b:titlec:%d:-1" % uid)])
    keyboard.append([btn("⬅️ Профиль", "b:prof:%d" % uid)])
    return text, keyboard


def _chat_kind(chat):
    return {"private": "user", "group": "group",
            "supergroup": "channel", "channel": "channel"}.get(chat.get("type", ""), "")


def _chat_title(chat):
    title = chat.get("title") or ""
    if not title:
        title = " ".join(x for x in (chat.get("first_name", ""), chat.get("last_name", "")) if x).strip()
    username = chat.get("username") or ""
    if username and ("@" + username) not in title:
        title = ("%s (@%s)" % (title, username)).strip()
    return title[:80]


def _looks_like_peer_ref(ref):
    """ID/@username/t.me-ссылка пира — чтобы не путать с id бейджа в мастерах."""
    ref = (ref or "").strip()
    if not ref or ref.startswith("@") or "t.me/" in ref:
        return bool(ref)
    head = ref.split()[0]
    return bool(re.fullmatch(r"-?\d{5,}", head))


def _probe_chat_id(bot, uid):
    """Число с клавиатуры -> авторитетный Bot API id через getChat.

    Голое число канала (5776472835 с t.me/c/...) раньше хранилось как
    позитивный «юзер» и клиент его никогда не находил (ищет по -chat.id).
    Пробуем формы до первой рабочей: как есть, -100... (канал) или голую
    минусовую (группа) — getChat сам говорит, что это за пир."""
    cands = [uid]
    if uid > 0:
        cands.append(-int("100" + str(uid)))
    else:
        digits = str(-uid)
        if digits.startswith("100") and len(digits) >= 11:
            cands.append(-int(digits[3:]))
        else:
            cands.append(-int("100" + digits))
    for cand in cands:
        try:
            chat = bot.api("getChat", {"chat_id": cand}, timeout=15)
            return int(chat["id"]), _chat_kind(chat), _chat_title(chat)
        except Exception:
            continue
    return None, "", ""


def resolve_peer_ref(bot, ref):
    """@username / t.me-ссылка / число ID -> (uid, kind, title) или (None, '', '')."""
    ref = (ref or "").strip()
    if not ref:
        return None, "", ""
    m = re.search(r"t\.me/c/(\d+)", ref)
    if m:
        return -int("100" + m.group(1)), "channel", ""
    m = re.search(r"t\.me/([A-Za-z0-9_]{3,})", ref)
    username = None
    if m:
        username = m.group(1)
    else:
        head = ref.split()[0]
        try:
            uid = int(head)
        except ValueError:
            uid = None
        if uid:
            probed = _probe_chat_id(bot, uid)
            if probed[0] is not None:
                return probed
            return uid, peer_kind(uid), ""
        if re.fullmatch(r"@?[A-Za-z_][A-Za-z0-9_]{3,31}", head):
            username = head.lstrip("@")
    if username:
        try:
            chat = bot.api("getChat", {"chat_id": "@" + username}, timeout=15)
            return int(chat["id"]), _chat_kind(chat), _chat_title(chat)
        except Exception as e:
            log("getChat failed:", e)
    return None, "", ""


def resolve_peer(bot, message):
    """Сообщение (пересылка любого типа / текст) -> (uid, kind, title)."""
    fo = message.get("forward_origin") or {}
    fo_type = fo.get("type")
    if fo_type == "user":
        user = fo.get("sender_user") or {}
        if user.get("id"):
            return int(user["id"]), "user", _chat_title(user)
    elif fo_type == "chat":
        chat = fo.get("sender_chat") or {}
        if chat.get("id"):
            uid = int(chat["id"])
            return uid, _chat_kind(chat) or peer_kind(uid), _chat_title(chat)
    elif fo_type == "channel":
        chat = fo.get("chat") or {}
        if chat.get("id"):
            return int(chat["id"]), "channel", _chat_title(chat)
    fwd = message.get("forward_from")
    if fwd and fwd.get("id"):
        return int(fwd["id"]), "user", _chat_title(fwd)
    fwd_chat = message.get("forward_from_chat")
    if fwd_chat and fwd_chat.get("id"):
        uid = int(fwd_chat["id"])
        return uid, _chat_kind(fwd_chat) or peer_kind(uid), _chat_title(fwd_chat)
    return resolve_peer_ref(bot, message.get("text") or "")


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
        bot.answer(cb_id, "Нет доступа. Твой id: %d" % user_id)
        return
    parts = data.split(":")
    action = parts[1] if len(parts) > 1 else ""

    def show(text, keyboard, toast=None):
        bot.edit(chat_id, msg_id, text, keyboard)
        bot.answer(cb_id, toast)
        st = STATES.get(chat_id)
        if st is not None and msg_id:
            st["prompt_id"] = msg_id

    try:
        if action == "home":
            STATES.pop(chat_id, None)
            text, kb = panel_view()
            show(text, kb, "Панель")
        elif action == "status":
            show(status_text(), [[btn("⬅️ Панель", "b:home")]], "Статус")
        elif action == "uid":
            STATES[chat_id] = {"step": "uid"}
            show("👤 Кому выдаём бейдж?\n\n"
                 "Пришли @username, ссылку t.me/… или ID числом —\n"
                 "или просто перешли сюда сообщение этого юзера, чата или канала.",
                 [[btn("✖️ Отмена", "b:home")]], "Жду…")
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
            show(text, kb, "%s %s" % (badge_label(bid, badge_def(bid)), "выдан" if has_now else "снят"))
        elif action == "ver" and len(parts) >= 3:
            uid = int(parts[2])
            with _lock:
                prof = _profile(load_data_locked(), uid)
                now_on = not (prof and prof.get("verified"))
            set_verified(uid, now_on)
            text, kb = profile_view(uid)
            show(text, kb, "Галочка %s" % ("включена" if now_on else "снята"))
        elif action == "title" and len(parts) >= 3:
            uid = int(parts[2])
            STATES[chat_id] = {"step": "title_text", "uid": uid}
            show("✏️ Пришли текст титула.\n«-» — снять титул.",
                 [[btn("✖️ Отмена", "b:prof:%d" % uid)]], "Жду текст…")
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
            show("🎨 Пришли цвета так: #7C5CFF #38BDF8\nВторой можно пропустить.",
                 [[btn("✖️ Отмена", "b:prof:%d" % uid)]], "Жду цвета…")
        elif action == "about" and len(parts) >= 3:
            uid = int(parts[2])
            STATES[chat_id] = {"step": "about", "uid": uid}
            show("📝 Пришли текст «о себе».\n«-» — убрать.",
                 [[btn("✖️ Отмена", "b:prof:%d" % uid)]], "Жду текст…")
        elif action == "revoke" and len(parts) >= 3:
            uid = int(parts[2])
            kb = [[btn("🧹 Да, снять всё", "b:revokeyes:%d" % uid)],
                  [btn("⬅️ Оставить", "b:prof:%d" % uid)]]
            show("Снять у %s бейджи, титул и «о себе»?" % peer_label(uid), kb)
        elif action == "revokeyes" and len(parts) >= 3:
            uid = int(parts[2])
            _changed, text = revoke_profile(uid)
            ptext, kb = profile_view(uid)
            show(ptext, kb, text)
        elif action == "deftap" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            with _lock:
                defn = load_data_locked().get("badges", {}).get(bid, {})
            mode = "sheet" if (defn.get("tap") or "sheet") == "text" else "text"
            _ok, msg_text = set_badge_tap(bid, mode)
            vtext, kb = def_view(bid)
            show(vtext, kb, msg_text)
        elif action == "deftaptext" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            STATES[chat_id] = {"step": "def_taptext", "id": bid}
            show("💬 Пришли текст, который покажется при тапе на бейдж.\n«-» — убрать свой текст.",
                 [[btn("✖️ Отмена", "b:def:%s" % bid)]], "Жду текст…")
        elif action == "titletap" and len(parts) >= 3:
            uid = int(parts[2])
            STATES[chat_id] = {"step": "title_taptext", "uid": uid}
            show("💬 Пришли текст, который покажется при тапе на титул.\n«-» — убрать.",
                 [[btn("✖️ Отмена", "b:prof:%d" % uid)]], "Жду текст…")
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
            show("🎨 Пришли цвета так: #7C5CFF #38BDF8\nВторой можно пропустить.",
                 [[btn("✖️ Отмена", "b:def:%s" % bid)]], "Жду цвета…")
        elif action == "defdel" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            kb = [[btn("🗑 Да, удалить", "b:defdelyes:%s" % bid)],
                  [btn("⬅️ Оставить", "b:def:%s" % bid)]]
            show("Удалить бейдж «%s»? Он снимется у всех носителей." % badge_label(bid, badge_def(bid)), kb)
        elif action == "defdelyes" and len(parts) >= 3:
            bid = ":".join(parts[2:])
            _ok, text = drop_badge(bid)
            vtext, kb = catalog_view()
            show(vtext, kb, text)
        elif action == "new":
            STATES[chat_id] = {"step": "def_id"}
            show("✨ Новый бейдж — шаг 1 из 3\n\nПридумай короткое имя латиницей, без пробелов (например: vip).",
                 [[btn("✖️ Отмена", "b:cat")]], "Жду имя…")
        elif action == "icon" and len(parts) >= 3:
            icon = parts[2]
            state = STATES.get(chat_id, {})
            bid = state.get("id")
            if not bid:
                bot.answer(cb_id, "Сначала нажми «Новый бейдж» и пришли имя бейджа.")
                return
            if icon == "sticker":
                STATES[chat_id] = {"step": "def_sticker", "id": bid}
                show("🖼 Пришли сюда стикер — картинку бейджа.\nПодойдёт статичный, анимированный (.tgs) или видео (.webm): он оживёт на бейдже ✨",
                     [[btn("✖️ Отмена", "b:cat")]], "Жду стикер…")
            elif icon == "text":
                STATES[chat_id] = {"step": "def_label", "id": bid}
                show("🔤 Пришли надпись бейджа (например: VIP).",
                     [[btn("✖️ Отмена", "b:cat")]], "Жду надпись…")
            else:
                state.update({"icon": icon})
                STATES[chat_id] = state
                kb = preset_keyboard("b:preset:")
                kb.append([btn("🎨 Свои цвета", "b:custom")])
                kb.append([btn("✖️ Отмена", "b:cat")])
                show("✨ Новый бейдж — шаг 3 из 3\n«%s» · %s %s\nВыбери цвет подложки:" % (bid, badge_emoji({"icon": icon}), ICON_RU.get(icon, icon)), kb)
        elif action == "preset" and len(parts) >= 3:
            idx = int(parts[2])
            _name, c1, c2, _emoji = COLOR_PRESETS[idx]
            finish_wizard(bot, chat_id, msg_id, cb_id, c1, c2)
        elif action == "custom":
            state = STATES.get(chat_id, {})
            state["step"] = "def_color"
            STATES[chat_id] = state
            show("🎨 Пришли цвета так: #7C5CFF #38BDF8\nВторой можно пропустить.",
                 [[btn("✖️ Отмена", "b:cat")]], "Жду цвета…")
        else:
            bot.answer(cb_id, "Эта кнопка уже не работает. Открой /panel")
    except Exception as e:
        log("callback error:", e)
        bot.answer(cb_id, "Что-то пошло не так. Напиши /panel — начнём заново.")


def finish_wizard(bot, chat_id, msg_id, cb_id, c1, c2):
    state = STATES.pop(chat_id, {})
    bid = state.get("id")
    if not bid:
        bot.answer(cb_id, "Создание уже отменено.")
        return
    icon = state.get("icon", "spark")
    if icon == "sticker":
        defn = {"sticker": state.get("sticker", bid + ".webp"),
                "stickerHash": state.get("stickerHash", ""), "color": c1, "color2": c2}
    elif icon == "text":
        defn = {"type": "text", "text": state.get("label", bid.upper()), "color": c1, "color2": c2}
    else:
        defn = {"icon": icon, "color": c1, "color2": c2}
    define_badge(bid, defn)
    text, kb = def_view(bid)
    done_text = "✨ Бейдж создан!\n\n" + text
    edited = False
    if msg_id:
        edited = bot.edit(chat_id, msg_id, done_text, kb)
    if not edited and state.get("prompt_id"):
        edited = bot.edit(chat_id, state["prompt_id"], done_text, kb)
    if not edited:
        bot.send(chat_id, done_text, kb)
    if cb_id:
        bot.answer(cb_id, "✨ Бейдж создан")


def icon_picker_view(bid):
    text = "✨ Новый бейдж — шаг 2 из 3\n«%s»\nВыбери, как бейдж выглядит:" % bid
    keyboard = []
    for i in range(0, len(ICON_ORDER), 4):
        row = [btn("%s %s" % (ICON_EMOJI[ic], ICON_RU.get(ic, ic)), "b:icon:%s" % ic) for ic in ICON_ORDER[i:i + 4]]
        keyboard.append(row)
    keyboard.append([btn("🖼 Стикер", "b:icon:sticker"), btn("🔤 Надпись", "b:icon:text")])
    keyboard.append([btn("✖️ Отмена", "b:cat")])
    return text, keyboard


def _wizard_reply(bot, chat_id, state, text, keyboard=None):
    """Ответ мастера: редактируем предыдущий промпт, а не плодим сообщения."""
    pid = state.get("prompt_id") if state else None
    if pid and bot.edit(chat_id, pid, text, keyboard):
        return pid
    mid = bot.send(chat_id, text, keyboard)
    if state is not None and mid and STATES.get(chat_id) is state:
        state["prompt_id"] = mid
    return mid


def _try_delete(bot, chat_id, message):
    try:
        mid = message.get("message_id")
        if mid:
            bot.api("deleteMessage", {"chat_id": chat_id, "message_id": mid}, timeout=10)
    except Exception:
        pass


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
    if step not in ("uid", "title_text", "title_color", "about", "def_id", "def_label",
                    "def_sticker", "def_taptext", "title_taptext", "def_color"):
        return False
    _try_delete(bot, chat_id, message)
    try:
        if step == "uid":
            bot.action(chat_id)
            uid, kind, title = resolve_peer(bot, message)
            if uid is None:
                _wizard_reply(bot, chat_id, state,
                              "Не смог понять, кто это 😕\n\nПришли @username, ссылку t.me/… или ID числом — или перешли сюда сообщение нужного юзера, чата или канала.",
                              [[btn("✖️ Отмена", "b:home")]])
                return True
            remember_peer(uid, kind, title)
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            _wizard_reply(bot, chat_id, state, vtext, kb)
            return True
        if step == "title_text":
            uid = state["uid"]
            value = text.strip()
            if value == "-":
                set_title(uid, "-")
                STATES.pop(chat_id, None)
                vtext, kb = profile_view(uid)
                _wizard_reply(bot, chat_id, state, "🏷 Титул снят.\n\n" + vtext, kb)
                return True
            state.update({"step": "title_pick", "text": value})
            STATES[chat_id] = state
            vtext, kb = title_color_view(uid, value)
            _wizard_reply(bot, chat_id, state, vtext, kb)
            return True
        if step == "title_color":
            colors = parse_colors(text)
            if colors is None:
                _wizard_reply(bot, chat_id, state,
                              "Не понял цвета 🤔\nНужно так: #7C5CFF #38BDF8 — второй можно пропустить.",
                              [[btn("✖️ Отмена", "b:home")]])
                return True
            uid = state["uid"]
            set_title(uid, state.get("text", ""), colors[0], colors[1])
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            _wizard_reply(bot, chat_id, state, "🏷 Титул обновлён\n\n" + vtext, kb)
            return True
        if step == "about":
            uid = state["uid"]
            set_about(uid, text.strip())
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            _wizard_reply(bot, chat_id, state, "📝 «О себе» обновлено\n\n" + vtext, kb)
            return True
        if step == "def_id":
            raw = text.strip()
            if _looks_like_peer_ref(raw):
                bot.action(chat_id)
                puid, pkind, ptitle = resolve_peer_ref(bot, raw)
                if puid is not None:
                    remember_peer(puid, pkind, ptitle)
                    with _lock:
                        prof = _profile(load_data_locked(), puid)
                    kb = [[btn("👤 Открыть профиль", "b:prof:%d" % puid)],
                          [btn("✖️ Отмена", "b:cat")]]
                    _wizard_reply(bot, chat_id, state,
                                  "🤔 «%s» похоже на юзера, чат или канал, а не на имя бейджа.\n\nБейджи выдаются в профиле:" % raw, kb)
                    STATES.pop(chat_id, None)
                    return True
            bid = raw.lower()
            if not re.fullmatch(r"[a-z][a-z0-9_-]{1,31}", bid):
                _wizard_reply(bot, chat_id, state, "Имя бейджа — с буквы, дальше латиница, цифры, _ и -, без пробелов (например: vip). Ещё раз?", [[btn("✖️ Отмена", "b:cat")]])
                return True
            with _lock:
                exists = bid in load_data_locked().get("badges", {})
            if exists:
                _wizard_reply(bot, chat_id, state, "Бейдж «%s» уже есть в каталоге. Придумай другое имя." % bid, [[btn("✖️ Отмена", "b:cat")]])
                return True
            new_state = {"step": "def_icon", "id": bid, "prompt_id": state.get("prompt_id")}
            STATES[chat_id] = new_state
            vtext, kb = icon_picker_view(bid)
            _wizard_reply(bot, chat_id, new_state, vtext, kb)
            return True
        if step == "def_label":
            label = text.strip().upper()
            if not (1 <= len(label) <= 24):
                _wizard_reply(bot, chat_id, state, "Надпись — от 1 до 24 символов. Ещё раз?", [[btn("✖️ Отмена", "b:cat")]])
                return True
            state.update({"step": "def_pick", "label": label, "icon": "text"})
            STATES[chat_id] = state
            kb = preset_keyboard("b:preset:")
            kb.append([btn("🎨 Свои цвета", "b:custom")])
            kb.append([btn("✖️ Отмена", "b:cat")])
            _wizard_reply(bot, chat_id, state, "✨ Новый бейдж — шаг 3 из 3\n«%s» · надпись «%s»\nВыбери цвет подложки:" % (state["id"], label), kb)
            return True
        if step == "def_sticker":
            st = message.get("sticker") or {}
            if not st.get("file_id"):
                _wizard_reply(bot, chat_id, state, "Это не стикер 🤔\nПришли именно стикер сюда — или нажми «Отмена».", [[btn("✖️ Отмена", "b:cat")]])
                return True
            # Анимированные (.tgs) и видео (.webm) стикеры поддерживаются:
            # клиент рендерит их стоковыми RLottie/AnimatedFile drawable.
            if st.get("is_animated"):
                ext, kind = ".tgs", "анимированный"
            elif st.get("is_video"):
                ext, kind = ".webm", "видео"
            else:
                ext, kind = ".webp", "статичный"
            bid = state["id"]
            try:
                info = bot.api("getFile", {"file_id": st["file_id"]})
                blob = fetch_bot_file(bot.token, info["file_path"])
            except Exception as e:
                log("sticker download failed:", e)
                _wizard_reply(bot, chat_id, state, "Не смог скачать стикер 😕\nПопробуй прислать его ещё раз.", [[btn("✖️ Отмена", "b:cat")]])
                return True
            os.makedirs(STICKERS_DIR, exist_ok=True)
            fname = bid + ext
            # Чистим старые файлы этого бейджа с другими расширениями.
            for stale_ext in (".webp", ".png", ".tgs", ".webm"):
                if stale_ext != ext:
                    try:
                        os.remove(os.path.join(STICKERS_DIR, bid + stale_ext))
                    except OSError:
                        pass
            with open(os.path.join(STICKERS_DIR, fname), "wb") as fh:
                fh.write(blob)
            state.update({"step": "def_pick", "icon": "sticker", "sticker": fname,
                          "stickerHash": hashlib.sha256(blob).hexdigest()})
            STATES[chat_id] = state
            kb = preset_keyboard("b:preset:")
            kb.append([btn("🎨 Свои цвета", "b:custom")])
            kb.append([btn("✖️ Отмена", "b:cat")])
            _wizard_reply(bot, chat_id, state, "🖼 %s стикер получен!\n✨ Новый бейдж — шаг 3 из 3\n«%s» · стикер\nВыбери цвет подложки:" % (kind.capitalize(), bid), kb)
            return True
        if step == "def_taptext":
            bid = state["id"]
            _ok, msg_text = set_badge_tap_text(bid, text.strip())
            STATES.pop(chat_id, None)
            vtext, kb = def_view(bid)
            _wizard_reply(bot, chat_id, state, "%s\n\n%s" % (msg_text, vtext), kb)
            return True
        if step == "title_taptext":
            uid = state["uid"]
            msg_text = set_title_tap(uid, text.strip())
            STATES.pop(chat_id, None)
            vtext, kb = profile_view(uid)
            _wizard_reply(bot, chat_id, state, "%s\n\n%s" % (msg_text, vtext), kb)
            return True
        if step == "def_color":
            colors = parse_colors(text)
            if colors is None:
                cancel = "b:cat" if ("icon" in state or "label" in state) else "b:def:%s" % state.get("id", "")
                _wizard_reply(bot, chat_id, state,
                              "Не понял цвета 🤔\nНужно так: #7C5CFF #38BDF8 — второй можно пропустить.",
                              [[btn("✖️ Отмена", cancel)]])
                return True
            if state.get("step") == "def_color" and "id" in state and "icon" not in state and "label" not in state:
                # кастомные цвета существующего бейджа из его карточки
                bid = state["id"]
                ok, msg_text = set_badge_colors(bid, colors[0], colors[1])
                STATES.pop(chat_id, None)
                vtext, kb = def_view(bid)
                _wizard_reply(bot, chat_id, state, "%s\n\n%s" % (msg_text, vtext), kb)
                return True
            # мастер создания нового бейджа
            STATES[chat_id] = state
            finish_wizard(bot, chat_id, None, None, colors[0], colors[1])
            return True
    except Exception as e:
        log("state route error:", e)
        bot.send(chat_id, "Что-то пошло не так 😕\nНапиши /panel — и заново.")
        STATES.pop(chat_id, None)
        return True
    return False


STICKER_MAX_BYTES = 2 * 1024 * 1024


def fetch_bot_file(token, file_path):
    """Скачать файл Bot API (getFile -> file_path) байтами. Лимит — от дурака."""
    url = "%s/file/bot%s/%s" % (TG_API, token, file_path)
    with urllib.request.urlopen(url, timeout=30) as resp:
        data = resp.read(STICKER_MAX_BYTES + 1)
    if len(data) > STICKER_MAX_BYTES:
        raise ValueError("sticker too large")
    return data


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
    "✨ Pengram Badges\n\n"
    "Всё делается кнопками — нажми /panel.\n\n"
    "👤 Профиль — выдать/снять бейджи, титул, галочку, «о себе»\n"
    "🎨 Каталог — создать и настроить бейджи\n"
    "🖥 Сервер — состояние\n\n"
    "Кому выдаём («<кто>» в командах):\n"
    "@username, ссылка t.me/… или ID числом.\n"
    "В панели проще всего переслать сообщение нужного юзера/чата/канала.\n\n"
    "Команды — запасной путь:\n"
    "/grant <кто> <бейдж…> — выдать бейджи\n"
    "/set <кто> <бейдж…> — заменить набор бейджей\n"
    "/revoke <кто> — снять всё\n"
    "/show <кто> — карточка профиля\n"
    "/list — каталог и носители текстом\n"
    "/title <кто> <текст|-> — титул у имени\n"
    "/verified <кто> on|off — галочка verified\n"
    "/def <id> <иконка> <#RRGGBB> [#RRGGBB] — новый бейдж (иконки: spark, gem, shield, crown, bolt, star, fire, heart)\n"
    "/deftext <id> <НАДПИСЬ> [#RRGGBB] [#RRGGBB] — бейдж-надпись\n"
    "/dropdef <id> — удалить бейдж\n"
    "/status — сервер\n"
    "/id — твой Telegram id"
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
                    bot.send(chat_id, "Нет доступа. Твой id: %d" % user_id)
                    return
                try:
                    target_uid = int(dparts[2])
                except ValueError:
                    bot.send(chat_id, "Не понял ID в этой команде 😕\nПроще кнопками: /panel")
                    return
                badge_id = "_".join(dparts[3:])
                if dparts[1] == "grant":
                    ok, msg_text = grant_badges(target_uid, [badge_id])
                    if ok:
                        msg_text = "✅ Бейдж %s выдан: %s" % (badge_label(badge_id, badge_def(badge_id)), peer_label(target_uid))
                else:
                    with _lock:
                        data = load_data_locked()
                        prof = _profile(data, target_uid)
                        if prof is None:
                            bot.send(chat_id, "У %s этого бейджа не было." % peer_label(target_uid))
                            return
                        if badge_id not in data.get("badges", {}):
                            bot.send(chat_id, "Бейджа «%s» нет в каталоге." % badge_id)
                            return
                        prof["badges"] = [b for b in prof.get("badges", []) if b != badge_id]
                        prof["updatedAt"] = now_ms()
                        _prune_profile(data, prof)
                        save_data_locked(data)
                    msg_text = "✅ Бейдж %s снят: %s" % (badge_label(badge_id, badge_def(badge_id)), peer_label(target_uid))
                bot.send(chat_id, msg_text)
                return
        if is_admin:
            if cmd == "help":
                bot.send(chat_id, HELP_TEXT)
            else:
                vtext, kb = panel_view()
                bot.send(chat_id, vtext, kb)
        else:
            bot.send(chat_id, "Твой Telegram id: %d\n"
                              "Отправь его владельцу Pengram — он добавит тебя в админы, и всё заработает." % user_id)
        return
    if cmd == "id":
        bot.send(chat_id, "Твой Telegram id: %d" % user_id)
        return
    if not is_admin:
        bot.send(chat_id, "Нет доступа. Твой id: %d" % user_id)
        return

    def cmd_uid(ref):
        uid, kind, title = resolve_peer_ref(bot, ref)
        if uid is None:
            bot.send(chat_id, "Не понял, кто это: «%s» 🤔\nПришли @username, ссылку t.me/… или ID числом." % ref)
            return None
        remember_peer(uid, kind, title)
        return uid

    try:
        if cmd == "grant" and len(args) >= 2:
            uid = cmd_uid(args[0])
            if uid is None:
                return
            _ok, msg_text = grant_badges(uid, args[1:])
            bot.send(chat_id, msg_text)
        elif cmd == "set" and len(args) >= 2:
            uid = cmd_uid(args[0])
            if uid is None:
                return
            _ok, msg_text = set_badges(uid, args[1:MAX_BADGES_PER_USER + 1])
            bot.send(chat_id, msg_text)
        elif cmd == "revoke" and len(args) >= 1:
            uid = cmd_uid(args[0])
            if uid is None:
                return
            _changed, msg_text = revoke_profile(uid)
            bot.send(chat_id, msg_text)
        elif cmd == "show" and len(args) >= 1:
            uid = cmd_uid(args[0])
            if uid is None:
                return
            bot.send(chat_id, profile_text(uid))
        elif cmd == "list":
            with _lock:
                data = load_data_locked()
                catalog = data.get("badges", {})
                lines = ["🎨 Бейджи (%d):" % len(catalog)]
                for bid in sorted(catalog):
                    d = catalog[bid]
                    line = "%s (%s)" % (badge_label(bid, d), bid)
                    if d.get("desc"):
                        line += " — " + d["desc"]
                    lines.append(line)
                profiles = [p for p in data.get("profiles", []) if p.get("badges")]
                lines.append("\n👥 Профили (%d):" % len(profiles))
                for p in profiles:
                    lines.append("  %s: %s" % (peer_label(p["userId"], p),
                                                ", ".join(badge_label(b, catalog.get(b)) for b in p.get("badges", []))))
            bot.send(chat_id, "\n".join(lines))
        elif cmd == "def" and len(args) >= 3:
            bid, icon, color = args[0], args[1], args[2]
            if _looks_like_peer_ref(bid) or not re.fullmatch(r"[A-Za-z][A-Za-z0-9_-]{1,31}", bid):
                bot.send(chat_id, "Похоже, «%s» — это юзер/чат/канал, а не имя бейджа.\nВыдача бейджей: /panel → Профиль." % bid)
                return
            color2 = args[3] if len(args) > 3 else color
            if icon not in ICONS:
                bot.send(chat_id, "Неизвестная иконка «%s». Есть: %s" % (icon, ", ".join(ICON_RU[i] for i in ICON_ORDER)))
                return
            if not valid_color(color) or not valid_color(color2):
                bot.send(chat_id, "Цвета — так: #7C5CFF #38BDF8 (второй можно пропустить).")
                return
            define_badge(bid, {"icon": icon, "color": color, "color2": color2})
            bot.send(chat_id, "✅ Бейдж готов: %s" % badge_label(bid, {"icon": icon}))
        elif cmd == "deftext" and len(args) >= 2:
            bid, textlbl = args[0], args[1].upper()
            if _looks_like_peer_ref(bid) or not re.fullmatch(r"[A-Za-z][A-Za-z0-9_-]{1,31}", bid):
                bot.send(chat_id, "Похоже, «%s» — это юзер/чат/канал, а не имя бейджа.\nВыдача бейджей: /panel → Профиль." % bid)
                return
            color = args[2] if len(args) > 2 else "#7C5CFF"
            color2 = args[3] if len(args) > 3 else color
            if not (1 <= len(textlbl) <= 24):
                bot.send(chat_id, "Надпись бейджа — от 1 до 24 символов.")
                return
            if not valid_color(color) or not valid_color(color2):
                bot.send(chat_id, "Цвета — так: #7C5CFF #38BDF8 (второй можно пропустить).")
                return
            define_badge(bid, {"type": "text", "text": textlbl, "color": color, "color2": color2})
            bot.send(chat_id, "✅ Бейдж-надпись готов: %s" % badge_label(bid, {"type": "text", "text": textlbl}))
        elif cmd == "title" and len(args) >= 2:
            uid = cmd_uid(args[0])
            if uid is None:
                return
            color = args[2] if len(args) > 2 else ""
            color2 = args[3] if len(args) > 3 else color
            if color and (not valid_color(color) or not valid_color(color2)):
                bot.send(chat_id, "Цвета — так: #7C5CFF #38BDF8 (второй можно пропустить).")
                return
            bot.send(chat_id, set_title(uid, args[1], color, color2))
        elif cmd == "verified" and len(args) >= 2:
            uid = cmd_uid(args[0])
            if uid is None:
                return
            state = args[1].lower()
            if state not in ("on", "off"):
                bot.send(chat_id, "Нужно on (включить) или off (выключить).")
                return
            bot.send(chat_id, set_verified(uid, state == "on"))
        elif cmd == "dropdef" and len(args) >= 1:
            _ok, msg_text = drop_badge(args[0])
            bot.send(chat_id, msg_text)
        elif cmd in ("status", "publish"):
            bot.send(chat_id, status_text())
        else:
            bot.send(chat_id, HELP_TEXT if is_admin else "Нет доступа. Твой id: %d" % user_id)
    except ValueError:
        bot.send(chat_id, "Не понял команду 🤔\n«Кто» — @username, ссылка t.me/… или ID числом; бейджи — из /list. Или кнопками: /panel")
    except Exception as e:
        log("command error:", e)
        bot.send(chat_id, "Что-то пошло не так 😕\nПопробуй /panel — там всё кнопками.")


def main():
    # HTTP раздаёт бейджи сразу (даже пока бот не настроен токеном)
    start_http()
    log("bot started, code updated:", code_stamp())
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
                if not text and not (message.get("forward_from") or message.get("forward_from_chat")
                                      or message.get("forward_origin") or message.get("sticker")):
                    continue
                if route_state_message(bot, chat_id, user_id, message):
                    continue
                if text:
                    handle_command(bot, chat_id, user_id, text)
            except Exception as e:
                log("handle error:", e)


if __name__ == "__main__":
    main()
