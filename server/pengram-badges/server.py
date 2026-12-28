#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Pengram Badges server — серверная система бейджей профиля для клиента Pengram.

Логика совместима с exteraGram-style API (profiles/badges), реализация и
данные — собственные. Только стандартная библиотека Python 3: ставится на
чистую Ubuntu одной командой (см. deploy.sh), ничего собирать не нужно.

Публичные ручки (отдаются всем, нужны только клиенту для чтения):
  GET  /health                                -> {"ok": true, ...}
  GET  /api/v1/profiles                       -> полный список бейджей (+ETag/304)
  GET  /api/v1/profiles/updates?since=<ms>    -> только изменения после since
  GET  /api/v1/profiles/{userId}              -> один профиль или 404

Админка (заголовок X-Admin-Token, токен генерирует deploy.sh):
  GET    /admin/profiles                      -> сырые данные как есть
  PUT    /admin/profiles/{userId}             -> {"badges": ["spark", ...]}
  DELETE /admin/profiles/{userId}             -> снять все бейджи с пользователя
  PUT    /admin/badges/{badgeId}              -> {"icon": "...", "color": "#RRGGBB", "color2": "#RRGGBB"}
  DELETE /admin/badges/{badgeId}              -> удалить определение бейджа

Формат ответа /api/v1/profiles (контракт с PengramBadges.java):
  {
    "version": 1,
    "updatedAt": <мс>,
    "badges":   {"<id>": {"icon": "<ключ иконки>", "color": "#RRGGBB", "color2": "#RRGGBB"}},
    "profiles": [{"userId": 123, "badges": ["<id>", ...]}]
  }

Иконки клиент рисует сам по ключу (spark/gem/shield/crown/bolt) — сервер
картинок не раздаёт, только метаданные. Поэтому бейджи Pengram выглядят
по-своему и не зависят от чужих ассетов.

Данные лежат рядом в data.json (создаётся из badges.seed.json при деплое),
перезаписываются атомарно. Токен админа: env BADGES_ADMIN_TOKEN или файл
admin.token рядом со скриптом.
"""

import hashlib
import hmac
import json
import os
import re
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

HERE = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(HERE, "data.json")
SEED_FILE = os.path.join(HERE, "badges.seed.json")
TOKEN_FILE = os.path.join(HERE, "admin.token")

HOST = os.environ.get("BADGES_HOST", "0.0.0.0")
PORT = int(os.environ.get("BADGES_PORT", "18080"))

ICONS = {"spark", "gem", "shield", "crown", "bolt", "star"}
COLOR_RE = re.compile(r"^#[0-9a-fA-F]{6}$")
MAX_BADGES_PER_USER = 8
MAX_BODY = 64 * 1024

_lock = threading.Lock()
_admin_fails = {}  # ip -> (count, last_ts): троттлинг чужих токенов
_data = None
_data_mtime = 0.0


def now_ms():
    return int(time.time() * 1000)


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


# --- RSA-подпись payload (SHA256withRSA, PKCS#1 v1.5, чистый stdlib) -------
# Приватный ключ живёт только на сервере (signing-key.pem). Клиент вшит
# публичным ключом и отклоняет payload без валидной подписи (fail-closed):
# подделать ответ с чужого адреса/MITM невозможно даже при голом HTTP.
import base64 as _b64

SIGNING_KEY_FILE = os.path.join(HERE, "signing-key.pem")
SIGNATURE_HEADER = "X-Pengram-Badges-Signature"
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
            sys.stdout.write("PengramBadges: signing-key.pem пропал, подписи отключены\n")
            sys.stdout.flush()
        _signing_key = None
        return None
    if _signing_key is not None and mt == _signing_key_mtime:
        return _signing_key
    with open(SIGNING_KEY_FILE, "r", encoding="utf-8") as fh:
        pem = "".join(line.strip() for line in fh if "-----" not in line)
    der = _b64.b64decode(pem)
    # PKCS#8: SEQUENCE { version, algId, privateKey OCTET STRING(PKCS#1) }
    _tag, seq_bytes, _end = _der_read_tlv(der, 0)
    octet = next(v for t, v in _der_children(seq_bytes) if t == 0x04)
    _tag2, rsa_bytes, _end2 = _der_read_tlv(octet, 0)
    ints = [int.from_bytes(v, "big") for t, v in _der_children(rsa_bytes) if t == 0x02]
    n, d = ints[1], ints[3]
    _signing_key = (n, d, (n.bit_length() + 7) // 8)
    _signing_key_mtime = mt
    _signature_cache.clear()
    sys.stdout.write("PengramBadges: signing key loaded\n")
    sys.stdout.flush()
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
    return _b64.b64encode(sig).decode("ascii")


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


def admin_token():
    env = os.environ.get("BADGES_ADMIN_TOKEN", "").strip()
    if env:
        return env
    try:
        with open(TOKEN_FILE, "r", encoding="utf-8") as fh:
            return fh.read().strip()
    except OSError:
        return ""


def valid_color(v):
    return isinstance(v, str) and COLOR_RE.match(v) is not None


class Handler(BaseHTTPRequestHandler):
    server_version = "PengramBadges/1.0"
    protocol_version = "HTTP/1.1"

    # --- утилиты -----------------------------------------------------------
    def setup(self):
        super().setup()
        self.connection.settimeout(15)

    def log_message(self, fmt, *args):
        sys.stdout.write("[%s] %s - %s\n" % (self.log_date_time_string(), self.address_string(), fmt % args))
        sys.stdout.flush()

    def send_json(self, code, obj, extra_headers=None):
        raw = json.dumps(obj, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        if extra_headers:
            for k, v in extra_headers.items():
                self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(raw)

    def send_raw(self, code, raw, headers):
        self.send_response(code)
        for k, v in headers.items():
            self.send_header(k, v)
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(raw)

    def send_signed_raw(self, code, raw, headers):
        sig = signature_for(raw)
        if sig is not None:
            headers = dict(headers)
            headers[SIGNATURE_HEADER] = sig
        self.send_raw(code, raw, headers)

    def read_json_body(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > MAX_BODY:
            return None
        raw = self.rfile.read(length)
        try:
            return json.loads(raw.decode("utf-8"))
        except Exception:
            return None

    def check_admin(self):
        token = admin_token()
        given = self.headers.get("X-Admin-Token", "")
        ip = self.client_address[0] if self.client_address else ""
        with _lock:
            fails, last = _admin_fails.get(ip, (0, 0.0))
            locked_out = fails >= 10 and time.time() - last < 60.0
        if locked_out or not token or not hmac.compare_digest(given, token):
            with _lock:
                fails, _last = _admin_fails.get(ip, (0, 0.0))
                _admin_fails[ip] = (fails + 1, time.time())
            time.sleep(min(0.2 * (fails + 1), 2.0))
            self.send_json(401, {"error": "unauthorized"})
            return False
        with _lock:
            _admin_fails.pop(ip, None)
        return True

    # --- маршруты ----------------------------------------------------------
    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, PUT, DELETE, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "X-Admin-Token, If-None-Match, Content-Type")
        self.send_header("Content-Length", "0")
        self.end_headers()

    def _guarded(self, handler):
        try:
            handler()
        except (BrokenPipeError, ConnectionResetError):
            pass
        except Exception:
            sys.stdout.write("PengramBadges: handler error\n")
            sys.stdout.flush()
            try:
                self.send_json(500, {"error": "internal"})
            except Exception:
                pass

    def do_GET(self):
        self._guarded(self._do_GET)

    def do_HEAD(self):
        self._guarded(self._do_GET)

    def _do_GET(self):
        parsed = urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        query = parse_qs(parsed.query)

        if path == "/health":
            with _lock:
                data = load_data_locked()
                count = len([p for p in data.get("profiles", []) if p.get("badges")])
            self.send_json(200, {"ok": True, "version": data.get("version", 1), "profiles": count})
            return

        if path == "/api/v1/profiles":
            with _lock:
                data = load_data_locked()
                raw = payload_bytes(data)
            etag = etag_of(raw)
            headers = {
                "ETag": etag,
                "Cache-Control": "public, max-age=300",
                "Access-Control-Allow-Origin": "*",
                "Access-Control-Expose-Headers": "ETag",
            }
            if self.headers.get("If-None-Match", "").strip() == etag:
                self.send_raw(304, b"", headers)
                return
            headers["Content-Type"] = "application/json; charset=utf-8"
            self.send_signed_raw(200, raw, headers)
            return

        if path == "/api/v1/profiles/updates":
            try:
                since = int(query.get("since", ["0"])[0])
            except ValueError:
                since = 0
            with _lock:
                data = load_data_locked()
                changed = [
                    {"userId": p["userId"], "badges": list(p.get("badges", []))}
                    for p in data.get("profiles", [])
                    if p.get("updatedAt", 0) > since and p.get("badges")
                ]
                removed = [d["userId"] for d in data.get("deleted", []) if d.get("updatedAt", 0) > since]
            raw = json.dumps({
                "version": data.get("version", 1),
                "updatedAt": data.get("updatedAt", 0),
                "profiles": changed,
                "deleted": removed,
            }, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
            self.send_signed_raw(200, raw, {
                "Access-Control-Allow-Origin": "*",
                "Content-Type": "application/json; charset=utf-8",
            })
            return

        m = re.match(r"^/api/v1/profiles/(\d+)$", path)
        if m:
            uid = int(m.group(1))
            with _lock:
                data = load_data_locked()
                prof = next((p for p in data.get("profiles", []) if p.get("userId") == uid and p.get("badges")), None)
                catalog = data.get("badges", {})
            if prof is None:
                self.send_json(404, {"error": "not_found", "userId": uid})
                return
            raw = json.dumps({
                "userId": uid,
                "badges": list(prof.get("badges", [])),
                "defs": {b: catalog.get(b, {}) for b in prof.get("badges", [])},
            }, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
            self.send_signed_raw(200, raw, {
                "Access-Control-Allow-Origin": "*",
                "Content-Type": "application/json; charset=utf-8",
            })
            return

        if path == "/admin/profiles":
            if not self.check_admin():
                return
            with _lock:
                data = load_data_locked()
                self.send_json(200, json.loads(json.dumps(data)))
            return

        if path == "/":
            self.send_json(200, {"service": "pengram-badges", "api": "/api/v1/profiles", "health": "/health"})
            return

        self.send_json(404, {"error": "not_found"})

    def do_PUT(self):
        self._guarded(self._do_PUT)

    def _do_PUT(self):
        path = urlparse(self.path).path.rstrip("/")
        if not self.check_admin():
            return

        m = re.match(r"^/admin/profiles/(-?\d+)$", path)
        if m:
            uid = int(m.group(1))
            if uid == 0 or uid < -9223372036854775807 or uid > 9223372036854775807:
                self.send_json(400, {"error": "bad userId"})
                return
            body = self.read_json_body()
            if not isinstance(body, dict):
                self.send_json(400, {"error": "expected profile object"})
                return
            # Патч титула/verified можно прислать без списка бейджей:
            # тогда текущий список профиля сохраняется как есть.
            has_patch = any(k in body for k in ("title", "titleColor", "titleColor2", "verified"))
            if "badges" not in body and not has_patch:
                self.send_json(400, {"error": "expected {\"badges\": [..]}"})
                return
            if "title" in body and (not isinstance(body["title"], str) or len(body["title"]) > 32):
                self.send_json(400, {"error": "title must be string <= 32 chars"})
                return
            for _ck in ("titleColor", "titleColor2"):
                if _ck in body and body[_ck] not in (None, "") and not valid_color(body[_ck]):
                    self.send_json(400, {"error": "%s must be #RRGGBB" % _ck})
                    return
            if "verified" in body and not isinstance(body["verified"], bool):
                self.send_json(400, {"error": "verified must be bool"})
                return
            with _lock:
                data = load_data_locked()
                profiles = data.setdefault("profiles", [])
                prof = next((p for p in profiles if p.get("userId") == uid), None)
                badges = body.get("badges")
                if badges is None:
                    badges = list(prof.get("badges", [])) if prof else []
                if len(badges) > MAX_BADGES_PER_USER or not all(isinstance(b, str) and 0 < len(b) <= 64 for b in badges):
                    self.send_json(400, {"error": "badges must be list of strings, max %d" % MAX_BADGES_PER_USER})
                    return
                unknown = [b for b in badges if b not in data.get("badges", {})]
                if unknown:
                    self.send_json(400, {"error": "unknown badge ids", "unknown": unknown})
                    return
                ts = now_ms()
                if prof is None:
                    prof = {"userId": uid, "badges": badges, "updatedAt": ts}
                    profiles.append(prof)
                else:
                    prof["badges"] = badges
                    prof["updatedAt"] = ts
                if "title" in body:
                    if body["title"]:
                        prof["title"] = body["title"]
                    else:
                        prof.pop("title", None)
                        prof.pop("titleColor", None)
                        prof.pop("titleColor2", None)
                if "titleColor" in body:
                    if body["titleColor"]:
                        prof["titleColor"] = body["titleColor"]
                    else:
                        prof.pop("titleColor", None)
                if "titleColor2" in body:
                    if body["titleColor2"]:
                        prof["titleColor2"] = body["titleColor2"]
                    else:
                        prof.pop("titleColor2", None)
                if "verified" in body:
                    if body["verified"]:
                        prof["verified"] = True
                    else:
                        prof.pop("verified", None)
                data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != uid]
                save_data_locked(data)
            self.send_json(200, {"ok": True, "userId": uid, "badges": badges,
                                 "title": prof.get("title", ""), "verified": bool(prof.get("verified"))})
            return

        m = re.match(r"^/admin/badges/([A-Za-z0-9_-]+)$", path)
        if m:
            badge_id = m.group(1)
            body = self.read_json_body()
            if not isinstance(body, dict):
                self.send_json(400, {"error": "expected badge definition object"})
                return
            icon = body.get("icon", "")
            color = body.get("color", "")
            color2 = body.get("color2", color)
            btype = body.get("type", "icon")
            text = body.get("text", "")
            if btype == "text":
                if not isinstance(text, str) or not (1 <= len(text) <= 24):
                    self.send_json(400, {"error": "text badge needs text 1..24 chars"})
                    return
            elif icon not in ICONS:
                self.send_json(400, {"error": "unknown icon", "icon": icon, "known": sorted(ICONS)})
                return
            if not valid_color(color) or not valid_color(color2):
                self.send_json(400, {"error": "color/color2 must be #RRGGBB"})
                return
            name = body.get("name", "")
            desc = body.get("desc", "")
            if not isinstance(name, str) or len(name) > 40 or not isinstance(desc, str) or len(desc) > 200:
                self.send_json(400, {"error": "name <= 40 chars, desc <= 200 chars"})
                return
            if btype == "text":
                definition = {"type": "text", "text": text, "color": color, "color2": color2}
            else:
                definition = {"icon": icon, "color": color, "color2": color2}
            if name:
                definition["name"] = name
            if desc:
                definition["desc"] = desc
            with _lock:
                data = load_data_locked()
                data.setdefault("badges", {})[badge_id] = definition
                save_data_locked(data)
            self.send_json(200, {"ok": True, "badge": badge_id, "definition": definition})
            return

        self.send_json(404, {"error": "not_found"})

    def do_DELETE(self):
        self._guarded(self._do_DELETE)

    def _do_DELETE(self):
        path = urlparse(self.path).path.rstrip("/")
        if not self.check_admin():
            return

        m = re.match(r"^/admin/profiles/(-?\d+)$", path)
        if m:
            uid = int(m.group(1))
            if uid == 0 or uid < -9223372036854775807 or uid > 9223372036854775807:
                self.send_json(400, {"error": "bad userId"})
                return
            with _lock:
                data = load_data_locked()
                ts = now_ms()
                before = len(data.get("profiles", []))
                data["profiles"] = [p for p in data.get("profiles", []) if p.get("userId") != uid]
                if len(data["profiles"]) != before:
                    data.setdefault("deleted", []).append({"userId": uid, "updatedAt": ts})
                    save_data_locked(data)
                existed = len(data["profiles"]) != before
            self.send_json(200, {"ok": True, "userId": uid, "existed": existed})
            return

        m = re.match(r"^/admin/badges/([A-Za-z0-9_-]+)$", path)
        if m:
            badge_id = m.group(1)
            with _lock:
                data = load_data_locked()
                existed = badge_id in data.get("badges", {})
                data.get("badges", {}).pop(badge_id, None)
                ts = now_ms()
                for p in data.get("profiles", []):
                    if badge_id in p.get("badges", []):
                        p["badges"] = [b for b in p["badges"] if b != badge_id]
                        p["updatedAt"] = ts
                save_data_locked(data)
            self.send_json(200, {"ok": True, "badge": badge_id, "existed": existed})
            return

        self.send_json(404, {"error": "not_found"})


def main():
    with _lock:
        load_data_locked()
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    server.daemon_threads = True
    sys.stdout.write("Pengram Badges server listening on %s:%d\n" % (HOST, PORT))
    sys.stdout.flush()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.shutdown()


if __name__ == "__main__":
    main()
