#!/usr/bin/env python3
"""Pengram: сторону сердечка в шторке плеера можно выбрать (по умолчанию справа).

Проверяет:
 - PengramConfig: ключ playerHeartSide, константы RIGHT=0/LEFT=1, дефолт RIGHT
   в геттере (кламп), сеттер, имя значения, ключ в экспортном списке;
 - PengramSettingsActivity: BTN_PLAYER_HEART_SIDE=1449, строка-селектор в блоке
   избранного плеера, клик открывает выбор «Справа/Слева» через showChoicePicker;
 - PengramMusicPlayerSheet: LEFT — likeButton первым в titleRow, иначе как раньше
   (после названия);
 - строки RU/EN на месте, индекс поиска содержит строку (SECTION_PLAYER).
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    config = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java')
    settings = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java')
    sheet = read('TMessagesProj/src/main/java/org/telegram/ui/Components/PengramMusicPlayerSheet.java')
    index = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java')
    ru = read('TMessagesProj/src/main/res/values-ru/strings.xml')
    en = read('TMessagesProj/src/main/res/values/strings.xml')

    # 1. Конфиг: ключ, константы, дефолт справа
    assert 'public static final String KEY_PLAYER_HEART_SIDE = "playerHeartSide";' in config
    assert 'public static final int PLAYER_HEART_RIGHT = 0;' in config
    assert 'public static final int PLAYER_HEART_LEFT = 1;' in config
    assert 'public static final int PLAYER_HEART_SIDE_COUNT = 2;' in config
    assert 'getIntCached(KEY_PLAYER_HEART_SIDE, PLAYER_HEART_RIGHT)' in config, \
        'дефолт стороны сердечка должен быть RIGHT'
    assert 'public static void setPlayerHeartSide(int value)' in config
    assert 'public static int getPlayerHeartSideName(int value)' in config
    assert '"playerHeartSide"' in config.split('smartTrackRecognition')[1].split('));')[0], \
        'ключ должен быть в экспортном списке рядом с остальными playerFav*'

    # 2. Настройки: кнопка, строка в блоке избранного, выбор по тапу
    assert 'private static final int BTN_PLAYER_HEART_SIDE = 1449;' in settings
    assert 'UItem.asSettingsCell(BTN_PLAYER_HEART_SIDE, R.drawable.ic_pengram_heart_outline,' in settings
    assert 'getString(R.string.PengramPlayerHeartSide)' in settings
    assert 'case BTN_PLAYER_HEART_SIDE:' in settings
    assert 'PengramConfig.setPlayerHeartSide(value);' in settings
    # строка живёт внутри блока включённого избранного плеера
    fav = settings.index('KEY_PLAYER_FAVORITES, false')
    row = settings.index('BTN_PLAYER_HEART_SIDE, R.drawable.ic_pengram_heart_outline')
    mini = settings.index('KEY_PLAYER_FAV_SHOW_MINI_PLAYER', fav)
    assert fav < row < mini, 'строка стороны сердечка должна стоять среди playerFav* строк'

    # 3. Шторка: обе ветки раскладки на месте
    assert 'PengramConfig.getPlayerHeartSide() == PengramConfig.PLAYER_HEART_LEFT' in sheet
    assert 'titleRow.addView(likeButton, 0,' in sheet, 'LEFT: сердечко первым в строке заголовка'
    assert 'titleRow.addView(likeButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));' in sheet, \
        'RIGHT (дефолт): прежняя позиция после названия'

    # 4. Строки и индекс
    maze = 'R.string.PengramPlayerHeartSide, PengramSettingsActivity.SECTION_PLAYER'
    assert maze in index, 'строка должна быть в поиске настроек (SECTION_PLAYER)'
    for key in ('PengramPlayerHeartSide', 'PengramPlayerHeartRight', 'PengramPlayerHeartLeft'):
        assert f'<string name="{key}">' in ru, f'нет RU строки {key}'
        assert f'<string name="{key}">' in en, f'нет EN строки {key}'
    assert 'Сердечко в шторке плеера' in ru
    assert 'Heart button in the player sheet' in en

    print('OK: сторона сердечка в шторке плеера выбирается (дефолт — справа), '
          'строка в настройках и поиске, обе раскладки на месте')


if __name__ == '__main__':
    main()
