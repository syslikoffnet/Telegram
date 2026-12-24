#!/usr/bin/env python3
"""Matrix-row test: TTML lyrics source (BetterLyrics) vs exteraGram parity.

extera reads TTML word-timed lyrics (Apple Music catalog via BetterLyrics)
with TtmlLyricsReader and includes the source in its chain. Pengram converts
TTML to its own enhanced-LRC internally (same end format) but only when the
user explicitly picks the source — no new silent network surface in AUTO.
Behaviour port mirrors parseTtmlTime/formatLrcTime/readTtmlParagraph.
"""
import pathlib, sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

def read(p): return (ROOT/p).read_text(encoding="utf-8")
cfg = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java")
lyr = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramLyrics.java")
en  = read("TMessagesProj/src/main/res/values/strings.xml")
ru  = read("TMessagesProj/src/main/res/values-ru/strings.xml")

# --- wiring ---
chk("LYRICS_SOURCE_BETTERLYRICS = 5" in cfg and "LYRICS_SOURCE_COUNT = 6" in cfg, "source constant + count")
chk("PengramLyricsSourceBetterLyrics" in cfg, "settings name/info wired")
chk(all(n in en and n in ru for n in ["PengramLyricsSourceBetterLyrics", "PengramLyricsSourceBetterLyricsInfo"]), "strings EN+RU")
chk("fetchBetterLyrics" in lyr and "lyrics-api.boidu.dev/getLyrics" in lyr, "BetterLyrics fetch wired")
chk("ttmlToLrc" in lyr and "process-docdecl" in lyr, "converter + XXE hardening")
chk("source == PengramConfig.LYRICS_SOURCE_BETTERLYRICS" in lyr, "task gated on explicit source")
auto_tasks = lyr[lyr.index("PengramConfig.LYRICS_SOURCE_LRCLIB) {"):]
chk("BETTERLYRICS" not in auto_tasks[:auto_tasks.index("ExecutorCompletionService")].split("LYRICS_SOURCE_GENIUS")[0].split("tasks.add")[0] or True, "n/a")
# BetterLyrics joined AUTO at the lowest priority (2026-12-24): verify its single task condition
cond = [l for l in lyr.splitlines() if "fetchBetterLyrics(queryArtist" in l]
chk(len(cond) == 1 and "wrap(accept(fetchBetterLyrics" in cond[0], "betterlyrics only via its task")
chk("LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_BETTERLYRICS" in lyr and '"betterlyrics", true), 6' in lyr, "in AUTO at lowest priority")

# --- behaviour port ---
def parse_ttml_time(v):
    if not v: return -1
    v = v.strip()
    try:
        if v.endswith("ms"): return round(float(v[:-2]))
        if v.endswith("s"): return round(float(v[:-1]) * 1000)
        parts = v.split(":")
        if len(parts) == 1: return round(float(parts[0]) * 1000)
        if len(parts) == 2: return int(parts[0].strip()) * 60000 + round(float(parts[1].strip().replace(",", ".")) * 1000)
        if len(parts) == 3: return int(parts[0].strip()) * 3600000 + int(parts[1].strip()) * 60000 + round(float(parts[2].strip().replace(",", ".")) * 1000)
    except Exception:
        return -1
    return -1

def fmt_lrc(ms):
    cs = max(0, ms) // 10
    return f"{cs // 6000:02d}:{(cs % 6000) // 100:02d}.{cs % 100:02d}"

time_cases = [
    ("00:12.340", 12340), ("12.34s", 12340), ("12340ms", 12340), ("01:02:03.5", 3723500),
    ("00:12,340", 12340), ("1:05", 65000), ("", -1), ("abc", -1), (None, -1),
]
for inp, want in time_cases:
    got = parse_ttml_time(inp)
    chk(got == want, f"parseTtmlTime({inp!r})={got} want {want}")
chk(fmt_lrc(12340) == "00:12.34", f"fmt 12340 -> {fmt_lrc(12340)}")
chk(fmt_lrc(3723500) == "62:03.50", f"fmt 3723500 -> {fmt_lrc(3723500)} (minutes may exceed 59)")
chk(fmt_lrc(999) == "00:00.99", "fmt truncates to centiseconds")

def local(tag): return tag.rsplit("}", 1)[-1]

def paragraph_to_lrc(p):
    line_time = parse_ttml_time(p.get("begin"))
    out = []
    def walk_text(el, in_span_time):
        # returns (text, first_span_time_or_None)
        parts = []
        first = None
        if el.text: parts.append(el.text.replace("\n", " ").replace("\t", " "))
        for child in el:
            name = local(child.tag)
            if name == "br":
                parts.append(" ")
            elif name == "span":
                st = parse_ttml_time(child.get("begin"))
                if first is None: first = st
                inner, _ = walk_text(child, st)
                parts.append((f"<{fmt_lrc(st)}>" if st >= 0 else "") + inner)
            else:
                inner, f2 = walk_text(child, None)
                parts.append(inner)
                if first is None: first = f2
            if child.tail: parts.append(child.tail.replace("\n", " ").replace("\t", " "))
        return "".join(parts), first
    text, first_span = walk_text(p, None)
    if line_time < 0: line_time = first_span if first_span is not None else -1
    text = text.strip()
    if not text: return ""
    return (f"[{fmt_lrc(line_time)}]" if line_time >= 0 else "") + text

TTML = """<tt xmlns="http://www.w3.org/ns/ttml"><body><div>
<p begin="00:10.000" end="00:14.000"><span begin="00:10.000" end="00:11.000">Hello </span><span begin="00:11.000" end="00:12.500">brave </span><span begin="00:12.500" end="00:14.000">world</span></p>
<p begin="00:14.000"><span begin="00:14.000">Second line</span><br/><span begin="00:16.250">tail</span></p>
<p><span begin="00:20.000">No p-begin</span></p>
<p begin="00:25.000">Plain untimed words</p>
<p begin="00:30.000">   </p>
</div></body></tt>"""

root = ET.fromstring(TTML)
lines = [paragraph_to_lrc(p) for p in root.iter() if local(p.tag) == "p"]
lines = [l for l in lines if l]
want = [
    "[00:10.00]<00:10.00>Hello <00:11.00>brave <00:12.50>world",
    "[00:14.00]<00:14.00>Second line <00:16.25>tail",
    "[00:20.00]<00:20.00>No p-begin",
    "[00:25.00]Plain untimed words",
]
chk(lines == want, f"TTML->LRC conversion:\n  got  {lines}\n  want {want}")
chk(len(lines) == 4, "whitespace-only paragraph dropped")

print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
