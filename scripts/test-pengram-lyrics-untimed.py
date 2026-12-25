#!/usr/bin/env python3
"""Тексты без таймкодов и подбор «Название - Автор».

1) Plain-текст без таймкодов в полном экране — статичный: активная строка
   не выдумывается по прогрессу трека (угаданная анимация не попадает в
   голос и выглядит ужасно). currentLine() возвращает -1; в тикере и в
   витрине анимаций строка по-прежнему одна активная.
2) В компактной шапке (тикер) первая строка plain-текста висела весь трек.
   Для текста без таймкодов тикер показывает название трека.
3) ID3 «Поручик - Трофимов Сергей» каталоги не находили по полному хвосту,
   а ворота отклоняли настоящего кандидата («Поручик»): хвост после
   последнего « - » пробуется отдельно — и в запросах, и в titleGate.
   Исполнитель «Трофим» против каталожного «Сергей Трофимов» теперь
   проходит префиксным совпадением токена имени (только для исполнителя).
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
java = root / 'TMessagesProj/src/main/java'

lyr = (java / 'org/telegram/messenger/PengramLyrics.java').read_text()
view = (java / 'org/telegram/ui/Components/PengramLyricsView.java').read_text()
fcv = (java / 'org/telegram/ui/Components/FragmentContextView.java').read_text()

# --- 1. titleGate: голова до « - » с обеих сторон, издание по-прежнему в exact
assert 'private static boolean titleGateExact' in lyr
assert 'headBeforeDash(wantTitle)' in lyr and 'headBeforeDash(gotTitle)' in lyr
assert 'private static String headBeforeDash' in lyr
assert 'lastIndexOf(" - ")' in lyr

# --- 2. исполнитель: префиксное совпадение только в artistGate ----------------
assert 'commonArtistTokens(want, got)' in lyr
assert 'private static boolean artistPrefixMatch' in lyr
assert 'titleGateExact' in lyr and 'titleGate(wantTitle, gotTitle)' not in lyr.replace(
    'private static boolean titleGate(String wantTitle, String gotTitle) {', ''), \
    'titleGate не должен рекурсивно вызывать сам себя'

# --- 3. запросы: голова названия в LRCLIB-вариантах и в Genius -----------------
assert 'addVariant(out, artist, headTitle)' in lyr
assert 'addVariant(out, "", headTitle)' in lyr
assert 'queries.add(artist + " " + headQuery)' in lyr

# --- 4. полный экран без таймкодов: статичный текст, без выдуманной анимации --
assert 'untimedCuts' not in view
assert 'buildUntimedCuts' not in view
assert 'final int estimated = (int) (progress * lines.size());' not in view
assert 'if (tickerMode || previewMode) {\n            return 0;\n        }\n        return -1;' in view
assert 'if (!timed && (a != activeLine || tickerMode))' in view

# --- 5. тикер шапки: без таймкодов — название трека вместо первой строки --------
assert 'PengramLyrics.hasTimings(PengramLyrics.parse(raw))' in fcv
assert 'PengramLyrics.titleOf(messageObject)' in fcv
assert 'final String tickerLyrics' in fcv

print('OK: plain-текст статичен без таймкодов, в шапке — название, подбор пробует «- Автор»')
