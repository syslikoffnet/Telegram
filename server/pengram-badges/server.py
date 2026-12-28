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

ICONS = {"spark", "gem", "shield", "crown", "bolt"}
COLOR_RE = re.compile(r"^#[0-9a-fA-F]{6}$")
MAX_BADGES_PER_USER = 8
MAX_BODY = 64 * 1024

_lock = threading.Lock()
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
    profiles = [
        {"userId": p["userId"], "badges": list(p.get("badges", []))}
        for p in data.get("profiles", [])
        if p.get("badges")
    ]
    return {
        "version": data.get("version", 1),
        "updatedAt": data.get("updatedAt", 0),
        "badges": data.get("badges", {}),
        "profiles": profiles,
    }


def payload_bytes(data):
    return json.dumps(
        public_payload(data), ensure_ascii=False, separators=(",", ":"), sort_keys=True
    ).encode("utf-8")


def etag_of(raw):
    return '"' + hashlib.sha256(raw).hexdigest() + '"'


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
        if not token or not hmac.compare_digest(given, token):
            self.send_json(401, {"error": "unauthorized"})
            return False
        return True

    # --- маршруты ----------------------------------------------------------
    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, PUT, DELETE, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "X-Admin-Token, If-None-Match, Content-Type")
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self):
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
            self.send_raw(200, raw, headers)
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
            self.send_json(200, {
                "version": data.get("version", 1),
                "updatedAt": data.get("updatedAt", 0),
                "profiles": changed,
                "deleted": removed,
            }, {"Access-Control-Allow-Origin": "*"})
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
            self.send_json(200, {
                "userId": uid,
                "badges": list(prof.get("badges", [])),
                "defs": {b: catalog.get(b, {}) for b in prof.get("badges", [])},
            }, {"Access-Control-Allow-Origin": "*"})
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
        path = urlparse(self.path).path.rstrip("/")
        if not self.check_admin():
            return

        m = re.match(r"^/admin/profiles/(\d+)$", path)
        if m:
            uid = int(m.group(1))
            body = self.read_json_body()
            if not isinstance(body, dict) or not isinstance(body.get("badges"), list):
                self.send_json(400, {"error": "expected {\"badges\": [..]}"})
                return
            badges = body["badges"]
            if len(badges) > MAX_BADGES_PER_USER or not all(isinstance(b, str) and b for b in badges):
                self.send_json(400, {"error": "badges must be list of strings, max %d" % MAX_BADGES_PER_USER})
                return
            with _lock:
                data = load_data_locked()
                unknown = [b for b in badges if b not in data.get("badges", {})]
                if unknown:
                    self.send_json(400, {"error": "unknown badge ids", "unknown": unknown})
                    return
                ts = now_ms()
                profiles = data.setdefault("profiles", [])
                prof = next((p for p in profiles if p.get("userId") == uid), None)
                if prof is None:
                    prof = {"userId": uid, "badges": badges, "updatedAt": ts}
                    profiles.append(prof)
                else:
                    prof["badges"] = badges
                    prof["updatedAt"] = ts
                data["deleted"] = [d for d in data.get("deleted", []) if d.get("userId") != uid]
                save_data_locked(data)
            self.send_json(200, {"ok": True, "userId": uid, "badges": badges})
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
            if icon not in ICONS:
                self.send_json(400, {"error": "unknown icon", "icon": icon, "known": sorted(ICONS)})
                return
            if not valid_color(color) or not valid_color(color2):
                self.send_json(400, {"error": "color/color2 must be #RRGGBB"})
                return
            definition = {"icon": icon, "color": color, "color2": color2}
            with _lock:
                data = load_data_locked()
                data.setdefault("badges", {})[badge_id] = definition
                save_data_locked(data)
            self.send_json(200, {"ok": True, "badge": badge_id, "definition": definition})
            return

        self.send_json(404, {"error": "not_found"})

    def do_DELETE(self):
        path = urlparse(self.path).path.rstrip("/")
        if not self.check_admin():
            return

        m = re.match(r"^/admin/profiles/(\d+)$", path)
        if m:
            uid = int(m.group(1))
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
