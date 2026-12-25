#!/usr/bin/env python3
"""Стекло на плашке закрепа (chatPinnedGlass) и отсутствие островка плеера.

Контракты:
  * ключ chatPinnedGlass (default false), сеттер оповещает слушателей;
  * строка тумблера есть в настройках (EN+RU), участвует в notifyChanged
    и раскрывает блок тонкой настройки стекла;
  * слой PengramGlassTintView лежит на плашке закрепа (index0) и читает
    плотность/блик пользовательских ползунков;
  * островок плеера вырезан целиком: ни класса, ни ключа, ни строки, ни
    крепления в LaunchActivity; PengramSurfaceGlass вернулся к исходному
    гейту isSettingsSurfaceGlass.
  * НОВОЕ (23.12, запрос пользователя): подложка строки песни в шапке
    (ticker в PengramLyricsView) получила выбор стиля — стекло / размытая
    обложка / градиент обложки / тема / без подложки. Это НЕ воскрешение
    PengramMusicIsland: оверлей по-прежнему отсутствует, а новые имена —
    HeaderIsland*, чтобы старые запреты выше остались в силе.
"""
from pathlib import Path
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
java = root / 'TMessagesProj/src/main/java/org/telegram'
cfg = (java / 'messenger/PengramConfig.java').read_text()
tint = (java / 'ui/Components/PengramGlassTintView.java').read_text()
surface = (java / 'ui/Components/PengramSurfaceGlass.java').read_text()
launch = (java / 'ui/LaunchActivity.java').read_text()
chat = (java / 'ui/ChatActivity.java').read_text()
settings = (java / 'ui/PengramSettingsActivity.java').read_text()
index = (java / 'ui/PengramSearchIndex.java').read_text()

# --- 1. Ключ закрепа: по умолчанию выключен, сеттер оповещает ---------------
assert 'KEY_CHAT_PINNED_GLASS = "chatPinnedGlass"' in cfg
assert 'isChatPinnedGlass() { return getBool(KEY_CHAT_PINNED_GLASS, false); }' in cfg
pinned_block = cfg.split('KEY_CHAT_PINNED_GLASS', 1)[1]
assert pinned_block.count('PengramGlassSkin.notifyChanged();') == 1

# --- 2. Настройки: строка, notifyChanged, тонкая настройка ------------------
assert 'check(PengramConfig.KEY_CHAT_PINNED_GLASS, false, getString(R.string.PengramChatPinnedGlass))' in settings
handler = settings.split('KEY_SETTINGS_SURFACE_GLASS.equals(key)', 1)[1].split('notifyChanged();', 1)[0]
assert 'KEY_CHAT_PINNED_GLASS.equals(key)' in handler
more = settings.split('isChatListHeaderGlass()', 1)[1].split('moreButton(GROUP_GLASS', 1)[0]
assert 'isChatPinnedGlass()' in more
assert 'isPlayerIslandGlass()' not in settings

# --- 3. Плашка закрепа: слой лежит под контентом, состояние синхронно -------
assert 'PengramGlassTintView(getContext(), themeDelegate, 14,' in chat
assert 'pinnedMessageView.addView(pinnedGlassTint, 0,' in chat
assert 'pinnedGlassTint.syncState();' in chat
assert 'public interface Gate' in tint  # шлюз вместо жёсткого ключа внутри слоя
assert '() -> PengramConfig.isChatPinnedGlass());' in chat  # ключ передаётся снаружи
assert 'PengramConfig.getGlassOpacity()' in tint
assert 'PengramConfig.isGlassSheenEnabled()' in tint
assert 'PengramGlassSkin.register(skinUpdate)' in tint and 'PengramGlassSkin.unregister(skinUpdate)' in tint

# --- 4. Строки EN+RU --------------------------------------------------------
for locale in ('values', 'values-ru'):
    resources = ET.parse(root / f'TMessagesProj/src/main/res/{locale}/strings.xml')
    names = {x.get('name') for x in resources.iter('string')}
    assert 'PengramChatPinnedGlass' in names, f'{locale}: нет PengramChatPinnedGlass'
    assert 'PengramPlayerIslandGlass' not in names, f'{locale}: островок ещё в строках'

# --- 5. Островок вырезан целиком -------------------------------------------
assert 'PengramPlayerIslandGlass' not in index
assert not (java / 'ui/Components/PengramMusicIsland.java').exists()
assert 'PengramMusicIsland' not in launch
assert 'PengramMusicIsland' not in cfg
assert 'KEY_PLAYER_ISLAND_GLASS' not in cfg
assert not (root / 'scripts/test-pengram-player-island.py').exists()
# PengramSurfaceGlass вернулся к исходному условию
assert 'return PengramConfig.isSettingsSurfaceGlass() && applicable.call();' in surface


# --- 6. Подложка островка строки в шапке: выбор стиля (HeaderIsland*) -------
lyrics_view = (java / 'ui/Components/PengramLyricsView.java').read_text()
ctx = (java / 'ui/Components/FragmentContextView.java').read_text()
assert 'HEADER_ISLAND_GLASS = 1' in cfg and 'HEADER_ISLAND_COVER_BLUR = 2' in cfg
assert 'HEADER_ISLAND_COVER_GRADIENT = 3' in cfg and 'HEADER_ISLAND_FROSTED = 5' in cfg
assert 'HEADER_ISLAND_COUNT = 6' in cfg
assert 'getHeaderIslandStyle()' in cfg or 'getHeaderIslandStyle(' in cfg
# Подложка рисуется ВСЕЙ полосой шапки в FragmentContextView (pengramDrawIslandBacking),
# а не пилюлей внутри бегущей строки: пилюля плавала куском посреди чёрной полосы (жалоба 23.12).
assert 'private void pengramDrawIslandBacking' in ctx
assert 'frameLayout.addView(pengramIslandBacking, 1,' in ctx
for mode in ('HEADER_ISLAND_COVER_BLUR', 'HEADER_ISLAND_COVER_GRADIENT',
             'HEADER_ISLAND_THEME', 'HEADER_ISLAND_NONE'):
    assert mode in ctx, f'стиль островка не рисуется на полосе: {mode}'
# GLASS — прозрачная полоса (только блик + волосяная линия), без заливки-«чёрной штуки»;
# FROSTED — матовое стекло поверх размытой обложки
assert 'HEADER_ISLAND_GLASS = 1' in cfg
assert 'ColorUtils.setAlphaComponent(surface, 152)' not in ctx
assert 'HEADER_ISLAND_FROSTED' in ctx and 'ColorUtils.setAlphaComponent(surface, 96)' in ctx
assert 'pengramDrawIslandCoverBitmap' in ctx
# Прозрачность подложки, высота полосы, тень текста шапки, живое превью в настройках
assert 'getHeaderIslandAlpha()' in cfg and 'pengramIslandBacking.setAlpha' in ctx
assert 'getHeaderIslandHeight()' in cfg and 'pengramIslandHeightApplied' in ctx
assert 'KEY_HEADER_LYRICS_SHADOW' in lyrics_view
assert 'PengramIslandPreviewView' in settings and 'headerIslandPreview' in settings
preview_view = (java / 'ui/Components/PengramIslandPreviewView.java').read_text()
assert 'saveLayerAlpha(null' in preview_view and 'canvas.setAlpha(' not in preview_view
assert 'drawTickerIsland' not in lyrics_view and 'setIslandCover' not in lyrics_view
assert 'pengramLoadIslandCover' in ctx
assert 'Utilities.stackBlurBitmap' in ctx  # обложка блюрится один раз на трек, в фоне
assert 'FileLoader.getInstance(UserConfig.selectedAccount)' in ctx
assert 'FileLoader.getInstance()' not in ctx  # getInstance требует номер аккаунта (CI #570)
assert 'getPathToAttach(thumb, true)' in ctx  # перегрузка (TLObject, boolean); (thumb, String) не существует
assert 'BTN_HEADER_ISLAND_STYLE' in settings
for locale in ('values', 'values-ru'):
    resources = ET.parse(root / f'TMessagesProj/src/main/res/{locale}/strings.xml')
    names = {x.get('name') for x in resources.iter('string')}
    assert 'PengramHeaderIslandGlass' in names, f'{locale}: нет PengramHeaderIslandGlass'
    assert 'PengramPlayerIslandGlass' not in names, f'{locale}: старое имя островка вернулось'

print('Стекло закрепа: chatPinnedGlass выключен по умолчанию, слой на плашке; '
      'островок плеера вырезан целиком: OK')
