#!/usr/bin/env python3
"""Pengram: сторону сердечка лайка трека в медиа-уведомлении (шторка телефона)
можно выбрать (по умолчанию справа). Настройка НЕ трогает шторку плеера
в приложении — там сердечко остаётся на исходной позиции.

Проверяет:
 - PengramConfig: ключ playerHeartSide, константы RIGHT=0/LEFT=1, дефолт RIGHT
   в геттере (кламп), сеттер, имя значения, хелпер isPlayerHeartRight, ключ в
   экспортном списке;
 - PengramSettingsActivity: BTN_PLAYER_HEART_SIDE=1449, строка-селектор в блоке
   избранного плеера, клик открывает выбор «Справа/Слева» через showChoicePicker;
 - MusicPlayerService: в buildNotification и updatePlaybackState сердечко
   добавляется первым только при LEFT, при RIGHT — последним (после repeat);
 - PengramMusicPlayerSheet: настройка не используется, позиция как раньше;
 - строки RU/EN на месте, индекс поиска содержит строку (SECTION_PLAYER).
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    config = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java')
    settings = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java') + read('TMessagesProj/src/main/java/org/telegram/ui/PengramMediaActivity.java') + read('TMessagesProj/src/main/java/org/telegram/ui/PengramSectionActivity.java')
    sheet = read('TMessagesProj/src/main/java/org/telegram/ui/Components/PengramMusicPlayerSheet.java')
    mps = read('TMessagesProj/src/main/java/org/telegram/messenger/MusicPlayerService.java')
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
    assert 'public static boolean isPlayerHeartRight()' in config
    assert '"playerHeartSide"' in config.split('smartTrackRecognition')[1].split('));')[0], \
        'ключ должен быть в экспортном списке рядом с остальными playerFav*'

    # 2. Настройки: кнопка, строка в блоке избранного, выбор по тапу
    assert 'protected static final int BTN_PLAYER_HEART_SIDE = 1449;' in settings
    assert 'UItem.asSettingsCell(BTN_PLAYER_HEART_SIDE, R.drawable.ic_pengram_heart_outline,' in settings
    assert 'getString(R.string.PengramPlayerHeartSide)' in settings
    assert 'case BTN_PLAYER_HEART_SIDE:' in settings
    assert 'PengramConfig.setPlayerHeartSide(value);' in settings
    # строка живёт внутри блока включённого избранного плеера
    fav = settings.index('KEY_PLAYER_FAVORITES, false')
    row = settings.index('BTN_PLAYER_HEART_SIDE, R.drawable.ic_pengram_heart_outline')
    mini = settings.index('KEY_PLAYER_FAV_SHOW_MINI_PLAYER', fav)
    assert fav < row < mini, 'строка стороны сердечка должна стоять среди playerFav* строк'

    # 3. Медиа-уведомление: RIGHT (дефолт) — сердечко последним, LEFT — первым
    assert 'final boolean pengramHeartRight = PengramConfig.isPlayerHeartRight();' in mps
    # builder: notification action и session custom action — по паре веток
    assert mps.count('pendingLike).build()') == 2, 'heart action: left-guard + right-end'
    assert mps.count('NOTIFY_LIKE, heartTitle, heartIcon') == 2, 'custom heart: left-guard + right-end'
    assert mps.count('if (!pengramHeartRight)') == 2
    assert mps.count('if (showFavHeart && pengramHeartRight)') == 2
    # справа (дефолт) сердечко идёт ПОСЛЕ repeat
    rep = mps.index('RepeatSong), pendingRepeat).build()')
    last_like = mps.rindex('pendingLike).build()')
    assert rep < last_like, 'при RIGHT сердечко добавляется после repeat'
    # updatePlaybackState зеркалит порядок для системных медиа-контролов
    assert 'if (!PengramConfig.isPlayerHeartRight())' in mps, 'session heart left-guard'
    assert 'if (PengramConfig.isPlayerHeartRight()' in mps, 'session heart right-end'

    # 4. Шторка плеера в приложении настройкой НЕ управляется
    assert 'PLAYER_HEART' not in sheet, 'настройка стороны — про уведомление, не про шторку плеера'
    assert 'titleRow.addView(likeButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));' in sheet, \
        'исходная позиция сердечка в шторке плеера'

    # 5. Строки и индекс
    maze = 'R.string.PengramPlayerHeartSide, PengramSettingsActivity.SECTION_PLAYER'
    assert maze in index, 'строка должна быть в поиске настроек (SECTION_PLAYER)'
    for key in ('PengramPlayerHeartSide', 'PengramPlayerHeartRight', 'PengramPlayerHeartLeft'):
        assert f'<string name="{key}">' in ru, f'нет RU строки {key}'
        assert f'<string name="{key}">' in en, f'нет EN строки {key}'
    assert 'Сердечко в шторке уведомлений' in ru
    assert 'Сердечко в шторке плеера' not in ru, 'старая формулировка про шторку плеера убрана'
    assert 'Heart button in the notification shade' in en
    assert 'Heart button in the player sheet' not in en

    print('OK: сторона сердечка в медиа-уведомлении выбирается (дефолт — справа), '
          'шторка плеера не затронута, строка в настройках и поиске')


if __name__ == '__main__':
    main()
