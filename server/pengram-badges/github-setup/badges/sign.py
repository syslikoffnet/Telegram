#!/usr/bin/env python3
"""Pengram Badges — сборка подписанного payload для GitHub-транспорта.

Запускается GitHub Actions при каждом изменении badges/data.json
(см. .github/workflows/badges.yml). Читает data.json, собирает payload
ровно в том же формате, что server.py, подписывает приватным ключом
из секрета репозитория BADGES_SIGNING_KEY (PEM целиком) и пишет
badges/dist/badges-signed.json:

    <payload JSON>
    PGBADGES-SIG:<base64 подписи>

Приложение скачивает этот файл с raw.githubusercontent.com и сверяет
подпись со встроенным публичным ключом (fail-closed).
Локально ключ можно положить рядом файлом signing-key.pem.
"""
import base64
import hashlib
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(HERE, "data.json")
DIST_FILE = os.path.join(HERE, "dist", "badges-signed.json")
_SHA256_DIGESTINFO = bytes.fromhex("3031300d060960864801650304020105000420")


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


def load_key_numbers():
    """(n, d, klen) из PEM: секрет BADGES_SIGNING_KEY или локальный файл."""
    pem = os.environ.get("BADGES_SIGNING_KEY", "").strip()
    if not pem:
        with open(os.path.join(HERE, "signing-key.pem"), "r", encoding="utf-8") as fh:
            pem = fh.read()
    body = "".join(line.strip() for line in pem.splitlines() if "-----" not in line)
    der = base64.b64decode(body)
    # PKCS#8: SEQUENCE { version, algId, privateKey OCTET STRING(PKCS#1) }
    _tag, seq_bytes, _end = _der_read_tlv(der, 0)
    octet = next(v for t, v in _der_children(seq_bytes) if t == 0x04)
    _tag2, rsa_bytes, _end2 = _der_read_tlv(octet, 0)
    ints = [int.from_bytes(v, "big") for t, v in _der_children(rsa_bytes) if t == 0x02]
    n, d = ints[1], ints[3]
    return n, d, (n.bit_length() + 7) // 8


def sign_payload(raw):
    n, d, klen = load_key_numbers()
    t = _SHA256_DIGESTINFO + hashlib.sha256(raw).digest()
    em = b"\x00\x01" + b"\xff" * (klen - len(t) - 3) + b"\x00" + t
    sig = pow(int.from_bytes(em, "big"), d, n).to_bytes(klen, "big")
    return base64.b64encode(sig).decode("ascii")


def main():
    with open(DATA_FILE, "r", encoding="utf-8") as fh:
        data = json.load(fh)
    raw = payload_bytes(data)
    signature = sign_payload(raw)
    os.makedirs(os.path.dirname(DIST_FILE), exist_ok=True)
    text = raw.decode("utf-8") + "\nPGBADGES-SIG:" + signature + "\n"
    with open(DIST_FILE, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(text)
    print("signed payload written: %s (%d bytes)" % (DIST_FILE, len(raw)))


if __name__ == "__main__":
    main()
