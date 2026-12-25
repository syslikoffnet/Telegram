#!/usr/bin/env python3
"""Кэш неудач текстов версионирован + транслит в подборе текстов.

1) Отказы поиска («нет текста») раньше ключились голым identity: когда
   подбор/гейты улучшались, треки с кэшированным отказом продолжали
   получать NOT_FOUND до истечения RETRY_AFTER. Теперь ключи несут
   FAIL_CACHE_VERSION — бамп версии разом инвалидирует старые отказы.
   Все чтения/записи идут через failKey()/failMetaKey(); легаси-ключи
   без версии ловит только isServiceKey по префиксу (чистка и счётчик).
2) Каталоги держат русские имена то кириллицей, то латиницей («Трофимов»
   ↔ «Trofimov») — гейты отклоняли верного кандидата. tokenMatch
   засчитывает транслит-равенство токенов без изменения размеров
   списков, префикс исполнителя работает между письменностями,
   norm-равенства пробуют транслит-форму, запросы LRCLIB/Genius
   получили транслит-варианты.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
lyr = (root / 'TMessagesProj/src/main/java/org/telegram/messenger/PengramLyrics.java').read_text()

# --- 1. версионированный fail-кэш ----------------------------------------------
assert 'private static final String FAIL_CACHE_VERSION = "v2";' in lyr
assert 'private static String failKey(String key)' in lyr
assert '"fail_" + FAIL_CACHE_VERSION + "_"' in lyr
assert '"fail_meta_" + FAIL_CACHE_VERSION + "_"' in lyr
assert '"fail_" + key' not in lyr
assert lyr.count('failKey(key)') >= 7
assert 'key.startsWith("fail_")' in lyr  # легаси-ключи: чистка/счётчик

# --- 2. транслит в подборе -------------------------------------------------------
assert 'private static String transliterate(String value)' in lyr
for frag in ('"shch"', '"yu"', '"ya"', '"zh"', '"kh"', '"ts"'):
    assert frag in lyr, frag
assert 'private static boolean tokenMatch(String left, String right)' in lyr
assert 'transliterate(left).equals(right) || transliterate(right).equals(left)' in lyr
assert 'transliterate(norm(wantTitle)).equals(norm(gotTitle))' in lyr
assert 'transliterate(wantNorm).equals(gotNorm)' in lyr
assert 'addVariant(out, transliterate(stripFeat(artist)), transliterate(stripPresentationNoise(title)));' in lyr
assert 'final String latinQuery = (transliterate(artist) + " " + transliterate(title)).trim();' in lyr

print('lyrics-failcache-translit: OK')
