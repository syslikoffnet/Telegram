#!/usr/bin/env python3
"""Zalgo filter: short combining chains (real languages) survive, long ones
are dropped whole, bidi overrides go, RLM/ALM stay. Python port mirrors the
Java algorithm in PengramConfig; source asserts pin the wiring."""
from pathlib import Path
import unicodedata

root = Path(__file__).resolve().parents[1]
java = root / 'TMessagesProj/src/main/java/org/telegram'
config = (java / 'messenger/PengramConfig.java').read_text()
msgobj = (java / 'messenger/MessageObject.java').read_text()
controller = (java / 'messenger/MessagesController.java').read_text()
dialogobj = (java / 'messenger/DialogObject.java').read_text()


def is_mark(c):
    # Mn/Me only (extera parity): Mc vowel signs are real language, not zalgo
    return ord(c) >= 0x0300 and unicodedata.category(c) in ('Mn', 'Me')


def is_zalgo_range(c):
    o = ord(c)
    return (0x0300 <= o <= 0x036F or 0x1AB0 <= o <= 0x1AFF
            or 0x1DC0 <= o <= 0x1DFF or 0x20D0 <= o <= 0x20FF or 0xFE20 <= o <= 0xFE2F)


def is_bidi(c):
    o = ord(c)
    return 0x202A <= o <= 0x202E or 0x2066 <= o <= 0x2069


def limit(c):
    return 2 if is_zalgo_range(c) else 4


def filter_zalgo(text):  # port of PengramConfig.filterZalgo (code-point based)
    sb = None
    run = 0
    run_start = -1
    run_limit = 4
    dropping = False
    for i, c in enumerate(text):
        if is_bidi(c):
            if sb is None:
                sb = list(text[:i])
            continue
        if is_mark(c):
            if sb is None:
                sb = list(text[:i])
            if run == 0:
                run_start = len(sb)
                run_limit = limit(c)
            else:
                run_limit = min(run_limit, limit(c))
            run += 1
            if run > run_limit:
                if not dropping:
                    del sb[run_start:]
                    dropping = True
            elif not dropping:
                sb.append(c)
        else:
            if sb is not None:
                sb.append(c)
            run = 0
            dropping = False
            run_limit = 4
    return text if sb is None else ''.join(sb)


# short chains are real language — untouched
assert filter_zalgo('1️⃣') == '1️⃣', repr(filter_zalgo('1️⃣'))
assert filter_zalgo('и\u0306') == 'и\u0306'          # decomposed й
assert filter_zalgo('е\u0308') == 'е\u0308'          # decomposed ё
assert filter_zalgo('e\u0301') == 'e\u0301'          # decomposed é
assert filter_zalgo('Tie\u0302\u0301ng Vie\u0323\u0302t') == 'Tie\u0302\u0301ng Vie\u0323\u0302t'  # Tiếng Việt decomposed
assert filter_zalgo('а\u0336б\u0336в\u0336') == 'а\u0336б\u0336в\u0336'  # strikethrough kept
assert filter_zalgo('क\u093f') == 'क\u093f'          # Indic vowel sign (Mc)
assert filter_zalgo('سلام\u200f') == 'سلام\u200f'      # RLM kept
assert filter_zalgo('привет') == 'привет'

# long chains vanish whole
assert filter_zalgo('a' + '\u0300' * 10 + 'b') == 'ab'
assert filter_zalgo('a' + '\u093c' * 6 + 'b') == 'ab'      # script marks: >4 dropped
assert filter_zalgo('a' + '\u093c' * 4 + 'b') == 'a' + '\u093c' * 4 + 'b'  # 4 kept
assert filter_zalgo('a' + '\u0300' * 2 + 'b') == 'a' + '\u0300' * 2 + 'b'  # exactly 2 kept

# bidi overrides removed, marks around them unaffected
assert filter_zalgo('x\u202Ey') == 'xy'
assert filter_zalgo('x\u2066y\u2069') == 'xy'
assert filter_zalgo('и\u0306\u202e') == 'и\u0306'

# matrix divergences vs the previous char-based version (extera-parity semantics):
# - Mc marks are not counted: a long Indic spacing-mark run is language, kept
assert filter_zalgo('क' + '\u093f' * 6) == 'क' + '\u093f' * 6
# - mixed run: limit is the MIN over the run (diacritic member caps the whole run)
assert filter_zalgo('a' + '\u0300' * 2 + '\u093c' * 2 + 'b') == 'ab'
assert filter_zalgo('a' + '\u093c' * 2 + '\u0300' * 2 + 'b') == 'ab'
# - Cyrillic combining block is a script: 3 kept, 5 dropped (limit 4, not 2)
assert filter_zalgo('а' + '\u0483' * 3) == 'а' + '\u0483' * 3
assert filter_zalgo('а' + '\u0483' * 5) == 'а'
# - supplementary-plane marks count as ONE code point (not two surrogates):
sup = chr(0x1D17B)  # MUSICAL SYMBOL COMBINING ACCENT, Mn, supplementary plane
assert unicodedata.category(sup) == 'Mn'
assert filter_zalgo('a' + sup * 3) == 'a' + sup * 3      # 3 kept (limit 4)
assert filter_zalgo('a' + sup * 5 + 'b') == 'ab'          # 5 dropped whole
assert filter_zalgo('a' + sup * 2 + '\u0300' * 2) == 'a'  # mixed min-limit, astral member

# source wiring
assert 'public static CharSequence filterZalgoSpannable(CharSequence text)' in config
assert 'isBidiOverrideChar' in config and 'zalgoRunLimit' in config
assert 'Character.codePointAt(text, i)' in config  # code-point iteration
assert 'COMBINING_SPACING_MARK' not in config      # Mc no longer counted
assert '0x0483' not in config and '\\u0483' not in config  # Cyrillic block not diacritic
assert 'filterZalgoSpannable(messageText)' in msgobj and '.toString()' not in msgobj.split('filterZalgoSpannable(messageText)')[0].split('\n')[-2]
assert 'user.first_name = PengramConfig.filterZalgo' not in controller
assert 'chat.title = PengramConfig.filterZalgo' not in controller
assert 'PengramConfig.filterZalgo(chat.title)' in dialogobj

print('Pengram zalgo filter (chains, bidi, spans, no cache rewrite): OK')
