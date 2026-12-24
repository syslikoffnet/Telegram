#!/usr/bin/env python3
"""Task 12 regression test: inline calculator extensions.

Verifies, statically:
  - min/max (multi-arg, incl. RU aliases мин/макс): the parser parses a
    comma/semicolon separated argument list with commaSeparatesArgs so a
    decimal comma still works inside ordinary single-arg functions;
  - floor/ceil/cbrt/log2/exp and hyperbolic sinh/cosh/tanh/asinh/acosh/atanh;
  - factorial: postfix '!' in parsePrimary, fact/factorial in applyFunction,
    integer loop + Lanczos gamma for fractional values;
  - 'this is a date, not a division': looksLikeDateOrTime guard (3-part
    dates, ISO dates, HH:mm) in both math suggestion builders, while
    two-part fractions (1/2) stay math;
  - time zones: TIME_ZONE_CONVERT_PATTERN + matchTimeZoneConversion +
    resolveTimeZone (city/abbreviation/offset tokens) wired into
    analyzeDirect as KIND_UNIT suggestions;
  - function-name detection in containsMathOperatorOrSuffix and operators
    '!' / ';' in containsMathOperator.
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

src = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramInlineCalc.java")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

# --- imports for the new machinery ---
for imp in ["import java.text.SimpleDateFormat;", "import java.util.Calendar;",
            "import java.util.TimeZone;", "import java.util.Date;"]:
    chk(imp in src, "import " + imp)

# --- min/max multi-arg ---
chk("boolean commaSeparatesArgs;" in src, "commaSeparatesArgs parser flag")
chk("private double parseMinMax(boolean isMin)" in src, "parseMinMax exists")
chk('s.charAt(pos) == \',\' || s.charAt(pos) == \';\'' in src, "min/max args split on ',' or ';'")
chk('acc = isMin ? Math.min(acc, next) : Math.max(acc, next);' in src, "min/max accumulate")
chk('"min".equals(ident) || "мин".equals(ident) || "max".equals(ident) || "макс".equals(ident)' in src,
    "min/max incl. RU aliases routed to parseMinMax")
chk("(ch == ',' && !commaSeparatesArgs)" in src, "decimal comma disabled only inside min/max args")
chk("final boolean savedSep = commaSeparatesArgs;\n                        commaSeparatesArgs = false;" in src,
    "single-arg functions restore decimal-comma parsing")
chk("Character.isLetter(s.charAt(pos)) || Character.isDigit(s.charAt(pos))" in src,
    "identifiers may contain digits (log2)")

# --- single-arg functions ---
for fn, impl in [
        ("floor", "Math.floor(arg)"), ("ceil", "Math.ceil(arg)"), ("cbrt", "Math.cbrt(arg)"),
        ("exp", "Math.exp(arg)"), ("sinh", "Math.sinh(arg)"), ("cosh", "Math.cosh(arg)"),
        ("tanh", "Math.tanh(arg)"), ("asinh", "Math.log(arg + Math.sqrt(arg * arg + 1.0))"),
        ("acosh", "Math.log(arg + Math.sqrt(arg * arg - 1.0))"),
        ("atanh", "0.5 * Math.log((1.0 + arg) / (1.0 - arg))"),
        ("log2", "Math.log(arg) / Math.log(2.0)")]:
    chk(f'case "{fn}":' in src and impl in src, f"function {fn} -> {impl}")
chk('case "fact":' in src and 'case "factorial":' in src, "fact/factorial function names")

# --- factorial ---
chk("while (pos < len && s.charAt(pos) == '!')" in src, "postfix '!' factorial in parser")
chk("value = applyFunction(\"fact\", value);" in src, "postfix uses the factorial impl")
chk("private static double factorial(double x)" in src, "factorial() helper")
chk("if (rounded > 170.0)" in src, "factorial overflow cap at 170")
chk("private static double gamma(double z)" in src and "LANCZOS" in src, "Lanczos gamma for fractional factorial")
chk("return gamma(x + 1.0);" in src, "fractional factorial goes through gamma")

# --- detection gates ---
chk('c == \'!\' || c == \';\'' in src, "'!' and ';' count as math operators")
for needle in ['low.contains("floor")', 'low.contains("ceil")', 'low.contains("cbrt")',
               'low.contains("sinh")', 'low.contains("tanh")', 'low.contains("min(")',
               'low.contains("max(")', 'low.contains("exp(")', 'low.contains("fact")',
               'low.endsWith("!")']:
    chk(needle in src, "detection: " + needle)

# --- date, not division ---
chk("private static boolean looksLikeDateOrTime(String expr)" in src, "looksLikeDateOrTime guard exists")
chk("TIME_LIKE_PATTERN" in src and "ISO_DATE_LIKE_PATTERN" in src and "DATE_LIKE_PATTERN" in src,
    "date/time patterns defined")
chk(src.count("if (looksLikeDateOrTime(expr))") >= 2, "guard applied in both math builders")
# semantics of the three patterns, mirrored from the Java regexes
TIME_LIKE = re.compile(r"^(\d{1,2}):(\d{2})$")
ISO_DATE = re.compile(r"^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$")
DATE_LIKE = re.compile(r"^(\d{1,2})([./-])(\d{1,2})\2(\d{2,4})$")
def looks(t):
    t = t.strip()
    m = TIME_LIKE.match(t)
    if m: return int(m.group(1)) <= 23 and int(m.group(2)) <= 59
    m = ISO_DATE.match(t)
    if m: return 1 <= int(m.group(2)) <= 12 and 1 <= int(m.group(3)) <= 31
    m = DATE_LIKE.match(t)
    if m: return 1 <= int(m.group(1)) <= 31 and 1 <= int(m.group(3)) <= 12
    return False
for expr, want in [("12/05/2026", True), ("24.12.2024", True), ("2024-12-24", True),
                   ("12:05", True), ("1/2", False), ("3.5", False), ("13/13/2026", False),
                   ("12:60", False), ("1/2/26", True)]:
    chk(looks(expr) == want, f"date-guard({expr!r}) == {want}")

# --- time zones ---
chk("TIME_ZONE_CONVERT_PATTERN" in src, "timezone conversion pattern")
chk("private static Suggestion matchTimeZoneConversion(String text)" in src, "timezone matcher exists")
chk("matchTimeZoneConversion(text)" in src, "timezone wired into analyzeDirect")
chk('Suggestion tz = matchTimeZoneConversion(text);' in src, "timezone step runs after explicit conversion")
chk("private static TimeZone resolveTimeZone(String token)" in src, "resolveTimeZone exists")
chk("TZ_OFFSET_PATTERN" in src and '"GMT%c%02d:%02d"' in src, "UTC+3 / +03:00 offset tokens")
for city in ['case "мск":', 'case "лондон":', 'case "london":', 'case "токио":', 'case "tokyo":',
             'case "нью-йорк":', 'case "new-york":', 'case "дубай":', 'case "dubai":',
             'case "владивосток":', 'return "Europe/Moscow";', 'return "Europe/London";',
             'return "Asia/Tokyo";']:
    chk(city in src, "zone map: " + city)
chk("fromZone.getID().equals(toZone.getID())" in src, "same-zone conversions suppressed")
chk('Calendar.getInstance(fromZone)' in src and "toCal.setTimeInMillis(instant)" in src,
    "instant converted between zones")
chk('"tz:" + fromZone.getID()' in src, "timezone suggestion signature")
# the conversion suggestion is a KIND_UNIT (⇄ badge in the enter view)
tz_body = re.search(r"matchTimeZoneConversion\(String text\) \{(.{0,4000})", src, re.S)
chk(bool(tz_body) and "KIND_UNIT," in tz_body.group(1), "timezone suggestion uses KIND_UNIT")
chk(bool(tz_body) and "overlapsUrl(text, m.start(), m.end())" in tz_body.group(1),
    "timezone match rejects URLs like explicit conversion")

# --- timezone regex semantics (mirrored) ---
TZ = re.compile(r"(?:^|(?<=\s))(=\s*)?(\d{1,2}):(\d{2})(?::(\d{2}))?\s*"
                r"([A-Za-zА-Яа-яЁё][A-Za-zА-Яа-яЁё0-9+\-.:]*|[+-]\d{1,2}(?::\d{2})?)?\s*"
                r"(?:во|в|into|to)(?=\s)\s*"
                r"([A-Za-zА-Яа-яЁё][A-Za-zА-Яа-яЁё0-9+\-.:]*|[+-]\d{1,2}(?::\d{2})?)", re.IGNORECASE)
for text, want in [
        ("15:00 МСК в Лондон", ("МСК", "Лондон")),
        ("18:30 UTC to +03:00", ("UTC", "+03:00")),
        ("созвон в 09:15 в Токио", (None, "Токио")),
        ("15:00 во Франкфурте", (None, "Франкфурте")),
        ("просто текст 12:45 без зоны", None),
        ("12:45", None)]:
    m = TZ.search(text)
    got = (m.group(5), m.group(6)) if m else None
    chk(got == want, f"tz regex {text!r} -> {got}")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
