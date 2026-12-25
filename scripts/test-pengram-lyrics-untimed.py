#!/usr/bin/env python3
"""Тексты без таймкодов и подбор «Название - Автор».

1) До этого plain-текст в полном экране рисовался замершим: currentLine()
   возвращал -1, ни подсветки, ни анимации, ни автоскролла — хотя
   lineProgress() равномерное распределение уже умел. Теперь активная
   строка оценивается по прогрессу трека.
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

# --- 4. полный экран без таймкодов: оценка строки по прогрессу ------------------
assert 'final int estimated = (int) (progress * lines.size());' in view
assert 'return tickerMode || previewMode ? 0 : -1;' not in view
assert 'if (!timed && (a != activeLine || tickerMode))' in view
assert 'enterAnim = timed ? 0 : 1;' not in view

# --- 5. тикер шапки: без таймкодов — название трека вместо первой строки --------
assert 'PengramLyrics.hasTimings(PengramLyrics.parse(raw))' in fcv
assert 'PengramLyrics.titleOf(messageObject)' in fcv
assert 'final String tickerLyrics' in fcv

print('OK: plain-текст анимируется по прогрессу, в шапке — название, подбор пробует «- Автор»')
