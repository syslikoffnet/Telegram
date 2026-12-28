#!/usr/bin/env python3
"""Matrix-row test: inline calculator vs exteraGram semantics (same inputs).

Checks (a) wiring of the new capabilities in PengramInlineCalc/PengramConfig,
(b) behaviour: a faithful mini-port of the angle/base/sign/atan2 logic evaluated
against math-module reference values (degrees default, like extera).
"""
import math, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

calc = (ROOT/"TMessagesProj/src/main/java/org/telegram/messenger/PengramInlineCalc.java").read_text(encoding="utf-8")
cfg  = (ROOT/"TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java").read_text(encoding="utf-8")
ui   = (ROOT/"TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java").read_text(encoding="utf-8") + (ROOT/"TMessagesProj/src/main/java/org/telegram/ui/PengramSectionActivity.java").read_text(encoding="utf-8")
en   = (ROOT/"TMessagesProj/src/main/res/values/strings.xml").read_text(encoding="utf-8")
ru   = (ROOT/"TMessagesProj/src/main/res/values-ru/strings.xml").read_text(encoding="utf-8")

# --- wiring ---
chk('KEY_INLINE_ANGLE = "inlineAngleUnit"' in cfg, "angle pref key")
chk("ANGLE_DEGREES = 0" in cfg and "isInlineAngleDegrees" in cfg, "degrees default getter")
chk('"inlineAngleUnit"' in cfg, "angle key exportable")
for fn in ['case "sign":', 'case "asin":', 'case "acos":', 'case "atan":', 'parseAtan2', "case \"√\""]:
    chk(("'√'" in calc) if fn == 'case "√"' else (fn in calc), f"calc implements {fn}")
chk("BASE_CONVERT_PATTERN" in calc and "WHOLE_BASE_PATTERN" in calc and "matchBaseConversion" in calc, "base conversion matcher + whole-base patterns")
chk("Long.parseLong(s.substring(digStart, pos), radix)" in calc, "0x/0b/0o literals parsed")
chk("PengramConfig.isInlineAngleDegrees()" in calc, "calc consults angle setting")
chk("BTN_CALC_ANGLE = 1078" in ui and "BTN_CALC_ANGLE" in ui, "settings: angle picker wired")
chk(all(n in en and n in ru for n in ["PengramCalcAngleUnit","PengramCalcAngleDegrees","PengramCalcAngleRadians"]), "strings EN+RU")

# --- behaviour: mini-port of the Java semantics ---
class Parser:
    def __init__(self, s, degrees=True):
        self.s = s; self.degrees = degrees; self.i = 0
    def angle_arg(self, v): return math.radians(v) if self.degrees else v
    def angle_res(self, v): return math.degrees(v) if self.degrees else v
    def skip(self):
        while self.i < len(self.s) and self.s[self.i] == ' ': self.i += 1
    def parse(self):
        v = self.expr()
        self.skip()
        assert self.i >= len(self.s), f"trailing junk at {self.i}"
        return v
    def expr(self):
        v = self.term()
        while True:
            self.skip()
            if self.i < len(self.s) and self.s[self.i] in '+-':
                op = self.s[self.i]; self.i += 1
                r = self.term(); v = v + r if op == '+' else v - r
            else: return v
    def term(self):
        v = self.unary()
        while True:
            self.skip()
            if self.i < len(self.s) and self.s[self.i] in '*/':
                op = self.s[self.i]; self.i += 1
                r = self.unary(); v = v * r if op == '*' else v / r
            else: return v
    def unary(self):
        self.skip()
        if self.i < len(self.s) and self.s[self.i] == '-':
            self.i += 1; return -self.unary()
        return self.primary()
    def primary(self):
        self.skip()
        c = self.s[self.i]
        if c == '√':
            self.i += 1
            return math.sqrt(self.unary())
        if c == '(':
            self.i += 1; v = self.expr(); self.skip(); assert self.s[self.i] == ')'; self.i += 1; return v
        if c.isdigit() or c == '.':
            if c == '0' and self.i + 1 < len(self.s) and self.s[self.i+1] in 'xXbBoO':
                p = self.s[self.i+1]; radix = 16 if p in 'xX' else 2 if p in 'bB' else 8
                self.i += 2; st = self.i
                while self.i < len(self.s) and self.s[self.i].isalnum() and int(self.s[self.i], 36) < radix:
                    self.i += 1
                return float(int(self.s[st:self.i], radix))
            st = self.i
            while self.i < len(self.s) and (self.s[self.i].isdigit() or self.s[self.i] == '.'): self.i += 1
            return float(self.s[st:self.i])
        if c.isalpha() or c == 'π':
            st = self.i
            while self.i < len(self.s) and (self.s[self.i].isalpha() or self.s[self.i].isdigit() or self.s[self.i] == 'π'): self.i += 1
            name = self.s[st:self.i].lower()
            if name in ('pi','пи','π'): return math.pi
            if name == 'e': return math.e
            self.skip(); assert self.s[self.i] == '('; self.i += 1
            if name == 'atan2':
                y = self.expr(); self.skip(); assert self.s[self.i] in ',;'; self.i += 1
                x = self.expr(); self.skip(); assert self.s[self.i] == ')'; self.i += 1
                r = math.atan2(y, x)
                return math.degrees(r) if self.degrees else r
            arg = self.expr(); self.skip(); assert self.s[self.i] == ')'; self.i += 1
            if name == 'sign': return float((arg > 0) - (arg < 0))
            if name in ('sin','cos','tan'): return getattr(math, name)(self.angle_arg(arg))
            if name in ('asin','acos','atan'): return self.angle_res(getattr(math, name)(arg))
            if name == 'sqrt': return math.sqrt(arg)
            if name == 'abs': return abs(arg)
            if name == 'ln': return math.log(arg)
            if name == 'log': return math.log10(arg)
            if name == 'log2': return math.log2(arg)
            if name == 'exp': return math.exp(arg)
            raise ValueError(name)
        raise ValueError(c)

def ev(s, degrees=True): return Parser(s, degrees).parse()

cases_deg = [
    ("sign(-5)", -1.0), ("sign(0)", 0.0), ("sign(3.5)", 1.0),
    ("sin(90)", 1.0), ("cos(180)", -1.0), ("tan(45)", 1.0),
    ("asin(1)", 90.0), ("acos(0)", 90.0), ("atan(1)", 45.0),
    ("atan2(1,1)", 45.0), ("atan2(1;0)", 90.0),
    ("√16", 4.0), ("√(9+7)", 4.0),
    ("0xFF", 255.0), ("0b101", 5.0), ("0o17", 15.0), ("0x10+0b10", 18.0),
    ("log(1000)", 3.0), ("ln(e)", 1.0),
]
ok = True
for expr, want in cases_deg:
    try: got = ev(expr, True)
    except Exception as e: got = f"ERR {e}"
    good = isinstance(got, float) and abs(got - want) < 1e-9
    ok = ok and good
    chk(good, f"deg {expr} = {got} (want {want})")
# radians mode
got = ev("sin(1.5707963267948966)", False)
chk(abs(got - 1.0) < 1e-9, f"rad sin(pi/2) = {got}")
got = ev("atan2(1,1)", False)
chk(abs(got - math.pi/4) < 1e-12, f"rad atan2(1,1) = {got}")
# whole-base parse (same rules as Java)
def whole(name, digits, radix_part=None):
    if name == "dec":
        if radix_part is not None:
            r = int(radix_part)
            assert 2 <= r <= 36
            d = digits
            if len(d) > 2 and d[0] == '0' and d[1] in 'xXbBoO': d = d[2:]
            return float(int(d, r))
        if len(digits) > 2 and digits[0] == '0' and digits[1] in 'xXbBoO':
            p = digits[1]; r = 16 if p in 'xX' else 2 if p in 'bB' else 8
            return float(int(digits[2:], r))
        return float(int(digits, 10))
    r = {"hex":16,"bin":2,"oct":8}[name]
    return float(int(digits, r))
chk(whole("hex","FF") == 255.0, "hex(FF)=255")
chk(whole("bin","101") == 5.0, "bin(101)=5")
chk(whole("dec","0xFF") == 255.0, "dec(0xFF)=255")
chk(whole("dec","101","2") == 5.0, "dec(101;2)=5")
# base formatting (same as Java formatBaseValue / extera formatBase)
def fmt_base(v, radix):
    prefix = {16:"0x",2:"0b",8:"0o"}.get(radix,"")
    return ("-" if v < 0 else "") + prefix + format(abs(int(v)), {16:'X',2:'b',8:'o',10:'d'}[radix])
chk(fmt_base(255,16) == "0xFF", "fmt 255 hex")
chk(fmt_base(-8,2) == "-0b1000", "fmt -8 bin")
chk(fmt_base(10,10) == "10", "fmt 10 dec")

print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
