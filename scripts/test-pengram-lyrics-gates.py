#!/usr/bin/env python3
"""Guards: lyrics identity gates — paren-group stripping (translations /
transliterations from Genius), depth-aware Genius page parsing, LRCLIB
duration slack only on exact identity, title-only fallbacks."""
import pathlib
import unicodedata

ROOT = pathlib.Path(__file__).resolve().parent.parent
F = ROOT / "TMessagesProj/src/main/java/org/telegram/messenger/PengramLyrics.java"
s = F.read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

check("paren-group stripper exists", "private static String stripParenGroups(String value)" in s)
check("coreTitle strips paren groups", "tokens(stripParenGroups(value))" in s)
check("artistGate strips paren groups", "tokens(stripParenGroups(wantLead))" in s and "tokens(stripParenGroups(gotLead))" in s)
check("genius tries follow-up queries", "geniusHitPath(query, artist, title)" in s and 'queries.add(title);' in s)
check("genius scans up to 5 hits", "b < hits.length() && b < 5" in s)
check("genius page parse is depth-aware", 'html.indexOf("<div", cursor)' in s and "depth--;" in s)
check("lrclib title-only variants", 'addVariant(out, "", stripPresentationNoise(title));' in s)
# cap 6 -> 8: creditless exact retry + credit variants were added
check("lrclib request cap raised to 8", "requests < 8" in s)
check("lrclib exact-identity duration slack", "diff <= Math.max(12, duration * 0.12)" in s)
check("unknown-duration certainty via gates", "!(titleGate(title, candidate.title) && artistGate(artist, candidate.artist))" in s)

# --- behavioral replica of the gate maths for the reported track ---
def norm(v):
    t = unicodedata.normalize("NFD", (v or "").lower())
    t = "".join(c for c in t if unicodedata.category(c) != "Mn")
    out = []
    for c in t:
        if c.isalnum():
            out.append(c)
        elif out and out[-1] != " ":
            out.append(" ")
    return " ".join("".join(out).strip().split())

def tokens(v):
    return [w for w in norm(v).split() if len(w) > 1 or w.isdigit()]

def strip_paren(v):
    out, depth = [], 0
    for c in v:
        if c in "([": depth += 1
        elif c in ")]": depth = max(0, depth - 1)
        elif depth == 0: out.append(c)
    return "".join(out)

EDITION = {"remix", "rework", "bootleg", "mashup", "flip", "live", "concert", "unplugged",
           "acoustic", "instrumental", "acapella", "karaoke", "cover", "demo", "slowed",
           "sloweddown", "reverb", "sped", "speedup", "spedup", "nightcore"}

def editions(v):
    w = set(tokens(v))
    r = set()
    for name, words in [("remix", {"remix", "rework", "bootleg", "mashup", "flip"}),
                        ("live", {"live", "concert", "unplugged"}), ("acoustic", {"acoustic"}),
                        ("instrumental", {"instrumental"}), ("cover", {"cover"}), ("demo", {"demo"})]:
        if w & words: r.add(name)
    return r

def core(v):
    return [x for x in tokens(strip_paren(v)) if x not in EDITION]

def common(a, b):
    used, n = set(), 0
    for l in a:
        for i, r in enumerate(b):
            if i not in used and l == r:
                used.add(i); n += 1; break
    return n

def title_gate(want, got):
    if editions(want) != editions(got): return False
    if norm(want) == norm(got): return True
    w, g = core(want), core(got)
    if not w or not g: return False
    c = common(w, g)
    return c >= min(len(w), len(g)) and abs(len(w) - len(g)) <= 1

check("reported track passes title gate", title_gate("мои песни опопсели", "мои песни опопсели (my songs have gone pop)"))
check("live-vs-studio still blocked", not title_gate("Song", "Song (Live)"))
check("acoustic-vs-studio still blocked", not title_gate("Song (Acoustic)", "Song"))
check("unrelated titles still blocked", not title_gate("мои песни опопсели", "совсем другая песня сегодня"))

check("deezer source wired in auto", 'fetchDeezer(queryArtist, queryTitle, duration)' in s and '"deezer", true), 2' in s)
check("deezer anonymous jwt flow", "auth.deezer.com/login/anonymous" in s and "deezerPipe(request.toString(), true)" in s)
check("deezer candidates gated", "if (!titleGate(title, gotTitle) || !artistGate(artist, gotArtist) || !durationGate(duration, gotDuration))" in s)
check("deezer words to enhanced lrc", 'deezerWords(lyrics.optJSONArray("synchronizedWordByWordLines"))' in s)
check("binimum source wired in auto", 'fetchBinimum(queryArtist, queryTitle, duration)' in s and '"binimum", true), 5' in s)
check("binimum https-only links", '!link.startsWith("https://")' in s)
check("betterlyrics in auto lowest priority", '"betterlyrics", true), 6' in s)
check("post helper exists", "private static String postUrl(String address, String jsonBody, String bearer)" in s)

# --- behavioral replica: stripCredits (prod/feat credits) + digit-token artist gate ---
import re as _re
def _is_credit_group(group):
    marks = {"prod", "produced", "producer", "created", "creator", "by", "feat", "ft", "featuring"}
    return any(t in marks for t in norm(group).split())
def strip_credits(title):
    r = _re.sub(r"(?i)\s+prod\.?\s+by\s+.+$", "", title.strip())
    while True:
        open_i = max(r.rfind("("), r.rfind("["))
        if open_i < 0: break
        close_ch = ")" if r[open_i] == "(" else "]"
        close_i = r.find(close_ch, open_i)
        if close_i < 0 or close_i != len(r) - 1: break
        if not _is_credit_group(r[open_i+1:close_i]): break
        r = r[:open_i].strip()
    return r or title.strip()
check("stripCredits cuts the JuloontheTrack credit", strip_credits("Я роняю запад (prod. by JuloontheTrack)") == "Я роняю запад")
check("stripCredits cuts stacked feat+prod credits", strip_credits("Song (feat. X) (prod. by Y)") == "Song")
check("stripCredits keeps version groups", strip_credits("Song (Live)") == "Song (Live)" and strip_credits("Song (Acoustic)") == "Song (Acoustic)")
check("stripCredits cuts bare prod-by suffix", strip_credits("Song prod. by Someone") == "Song")
def _all_digits(t): return t.isdigit()
def digit_tokens_equal(want, got):
    wh = any(_all_digits(t) for t in want); gh = any(_all_digits(t) for t in got)
    if wh != gh: return False
    if not wh: return True
    return all(t in got for t in want if _all_digits(t)) and all(t in want for t in got if _all_digits(t))
def artist_gate_replica(want_artist, got_artist):
    want, got = tokens(want_artist), tokens(got_artist)
    if not want or not got: return False
    common = len(set(want) & set(got))
    if not digit_tokens_equal(want, got): return False
    return common >= min(len(want), len(got)) and (common / max(len(want), len(got)) >= 0.6 or abs(len(want) - len(got)) <= 1)
check("Baby != Baby 19 (foreign text blocked)", not artist_gate_replica("Baby 19", "Baby"))
check("Baby 19 == Baby 19", artist_gate_replica("Baby 19", "Baby 19"))
check("FACE == FACE", artist_gate_replica("FACE", "FACE"))
check("catalog lists both artists, tag only lead", artist_gate_replica("зизи", "зизи вайсоянг"))
check("two extra co-artists still blocked", not artist_gate_replica("зизи", "зизи вайсоянг третий"))
check("stripFeat cuts bare comma", '" & ", ", ", ","' in s)
check("genius container marker relaxed", 'html.indexOf("data-lyrics-container", from)' in s)
check("genius json fallback exists", "geniusJsonLyrics(html)" in s and '\\"plain\\":\\"' in s)
check("search deadline fits slow genius page", "SEARCH_DEADLINE = 20000" in s)
check("Java pins the same rules", "digitTokensEqual(want, got)" in s and ">= 0.6f" in s and "max - min <= 1" in s and "stripCredits(title)" in s)

print("\nALL PASSED")
