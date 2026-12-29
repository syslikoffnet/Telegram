#!/usr/bin/env python3
"""Matrix-row test: external translator providers (Google + Yandex keyless).

Behaviour ports mirror PengramChatTranslator.yandexLang / parseYandexResponse /
chunking exactly; wiring asserts pin the config/UI/secret-chat guards.
Microsoft (extera) is intentionally absent: it needs a sealed key we don't have.
"""
import json, pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

def read(p): return (ROOT/p).read_text(encoding="utf-8")
cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
tr  = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramChatTranslator.java")
ui  = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramChatsActivity.java")
en  = read("TMessagesProj/src/main/res/values/strings.xml")
ru  = read("TMessagesProj/src/main/res/values-ru/strings.xml")

# --- wiring ---
chk("EXTERNAL_TRANSLATOR_YANDEX = 2" in cfg, "Yandex provider constant")
chk("value == EXTERNAL_TRANSLATOR_YANDEX" in cfg, "config accepts Yandex value (get+set clamp)")
chk("getExternalTranslator() != PengramConfig.EXTERNAL_TRANSLATOR_TELEGRAM" in tr, "isEnabled covers both externals")
chk("!DialogObject.isEncryptedDialog(dialogId)" in tr, "secret chats still excluded")
chk("translateWithYandex" in tr and "dispatchTranslate" in tr, "dispatch routes Yandex vs Google")
chk("translate.yandex.net/api/v1/tr.json/translate" in tr, "Yandex endpoint wired")
chk("srv=android" in tr, "keyless srv=android id")
chk("YANDEX_UUID" in tr and 'replace("-", "")' in tr, "per-install uuid without dashes")
chk("HttpURLConnection" in tr, "HttpURLConnection transport (no OkHttp)")
chk("cacheKeyFor" in tr and tr.count("cacheKeyFor(") >= 3, "cache key includes provider")
chk("PengramExternalTranslatorYandex" in ui and "EXTERNAL_TRANSLATOR_YANDEX" in ui, "settings picker + name res")
chk("PengramExternalTranslatorYandex" in en and "PengramExternalTranslatorYandex" in ru, "strings EN+RU")
chk("alternativeTranslate" in tr, "Google path retained")

# --- behaviour: yandexLang port ---
def yandex_lang(lng):
    if lng is None: return None
    code = lng.strip().lower()
    if code == "iw": code = "he"
    cut = len(code)
    d = code.find('-')
    if d > 0: cut = min(cut, d)
    u = code.find('_')
    if u > 0: cut = min(cut, u)
    return code[:cut]

lang_cases = [
    (None, None), ("en", "en"), ("EN", "en"), ("iw", "he"), ("he", "he"),
    ("pt-BR", "pt"), ("zh-CN", "zh"), ("zh_TW", "zh"), ("ru-RU", "ru"),
    ("sr-Latn", "sr"), ("  de  ", "de"),
]
for inp, want in lang_cases:
    got = yandex_lang(inp)
    chk(got == want, f"yandexLang({inp!r}) = {got!r} want {want!r}")

# lang param composition (from translateWithYandex)
def lang_param(frm, to):
    t = yandex_lang(to)
    if not t: return None
    f = yandex_lang(frm)
    return t if (f is None or f == "" or f == t) else f"{f}-{t}"
chk(lang_param(None, "ru") == "ru", "auto-detect: lang=target only")
chk(lang_param("en", "ru") == "en-ru", "explicit pair en-ru")
chk(lang_param("ru", "RU") == "ru", "same-language collapses to target")
chk(lang_param("iw", "en") == "he-en", "iw normalised in pair")

# --- behaviour: parseYandexResponse port ---
def parse_yandex(body, http_status):
    rate = False
    if not body:
        return None, (http_status == 429)
    try:
        j = json.loads(body)
    except Exception:
        return None, False
    code = j.get("code", 200 if 200 <= http_status < 300 else http_status)
    if code in (429, 1052) or http_status == 429:
        return None, True
    if code != 200 or "text" not in j:
        return None, False
    arr = j["text"]
    if not arr: return None, False
    return arr[0], False

cases = [
    ('{"code":200,"lang":"en-ru","text":["привет"]}', 200, ("привет", False)),
    ('{"code":429,"message":"too many"}', 200, (None, True)),
    ('{"code":1052}', 429, (None, True)),
    ('{"code":501,"message":"unsupported"}', 400, (None, False)),
    ('{"code":200,"text":[]}', 200, (None, False)),
    ('not json', 200, (None, False)),
    ('', 429, (None, True)),
    ('', 500, (None, False)),
    ('{"text":["hola"]}', 200, ("hola", False)),  # code defaults from HTTP 200
]
for body, st, want in cases:
    got = parse_yandex(body, st)
    chk(got == want, f"parse status={st} body={body[:30]!r} -> {got} want {want}")

# --- behaviour: chunking never splits a surrogate pair (port of the loop guard) ---
def chunk_bounds(text, limit=4500):
    bounds = []
    start = 0
    while start < len(text):
        end = min(len(text), start + limit)
        if end < len(text):
            cut = end
            while cut > start + 1024 and not text[cut-1].isspace():
                cut -= 1
            if cut > start and text[cut-1].isspace():
                end = cut
            elif 0xD800 <= ord(text[end-1]) <= 0xDBFF:  # high surrogate in Java chars
                end -= 1
        bounds.append((start, end))
        start = end
    return bounds

# Java-string surrogate case: build via utf-16 units
units = [0x41] * 4600 + [0xD83D, 0xDE00] + [0x42] * 100  # 'A'*4600 + emoji + 'B'*100
text = bytes(units, 'big') if False else None
# emulate with python str of surrogates
s = "A" * 4499 + "\ud83d\ude00" + "B" * 200
b = chunk_bounds(s, 4500)
ok = all(not (0xD800 <= ord(s[e-1]) <= 0xDBFF) for _, e in b if e < len(s))
chk(ok, f"chunk bounds avoid splitting high surrogate: {b}")
chk("".join(s[a:e] for a, e in b) == s, "chunks reassemble losslessly")

print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
