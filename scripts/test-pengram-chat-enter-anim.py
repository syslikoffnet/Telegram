#!/usr/bin/env python3
"""Приёмка: анимация входа в чат (тумблер, по умолчанию выкл) + защита от чёрного кадра стекла.

Тумблер обязан существовать, быть выключен по базе, быть выведен в настройках
и включать/выключать реальный код перехода (а не быть мёртвой строкой).
Первый кадр стекла не должен рисоваться, пока сцена не захвачена источником —
иначе на тёмных обоях видна чёрная вспышка при входе в чат.
Путь отправки остаётся байт-в-байт мастерским.
"""
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE = '4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7'
SEND_FILES = [
    'TMessagesProj/src/main/java/org/telegram/ui/TextMessageEnterTransition.java',
    'TMessagesProj/src/main/java/org/telegram/ui/MessageEnterTransitionContainer.java',
    'TMessagesProj/src/main/java/org/telegram/ui/recyclerview/ChatListItemAnimator.java',
]
# ChatMessageCell и MessageObject обновлены апстримом13.1.1: байт-паритет с
# мастер-тегом заменён маркерной контрактурой — золотые патчи Pengram и новые
# строки13.1.1 обязаны присутствовать в файле (любая потеря при будущих мержах = фейл).
SEND_MARKER_FILES = {
    'TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java':
        'scripts/testdata/send_gold_chat_message_cell.txt',
    'TMessagesProj/src/main/java/org/telegram/messenger/MessageObject.java':
        'scripts/testdata/send_gold_message_object.txt',
}



def require_base():
    """В shallow-клоне базы 4a0740dc нет: git diff вернёт 128, и assert ложно
    решит, что файлы отличаются от мастера. Честно пропускаемся (77)."""
    res = subprocess.run(['git', 'cat-file', '-e', BASE], cwd=ROOT, capture_output=True)
    if res.returncode != 0:
        print(f'SKIP: база {BASE} недоступна в этом клоне, нужен fetch-depth: 0 '
              f'(git fetch --depth=1 origin {BASE} или fetch-depth: 0)', file=sys.stderr)
        sys.exit(77)

def require_master_parity(paths):
    """Байт-паритет с мастером 6121048fa (13.5.0) по sha256-пинам testdata:
    коммит апстрима не предок форка, git-объекта в CI нет."""
    import hashlib
    pins = {}
    for line in (ROOT / 'scripts/testdata/upstream_6121048fa_send_sha256.txt').read_text(encoding='utf-8').splitlines():
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        h, p = line.split(None, 1)
        pins[p.strip()] = h
    for path in paths:
        data = (ROOT / path).read_bytes()
        assert hashlib.sha256(data).hexdigest() == pins.get(path), \
            f'{path} отличается от мастера 6121048fa'


def read(path):
    return (ROOT / path).read_text(encoding='utf-8')


def main():
    # A. Конфиг: ключ ровно с этим именем, по умолчанию false, есть сеттер
    cfg = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java')
    assert 'KEY_CHAT_ENTER_ANIM = "chatEnterAnim"' in cfg, 'нет ключа chatEnterAnim'
    assert 'isChatEnterAnim() { return getBool(KEY_CHAT_ENTER_ANIM, false); }' in cfg, \
        'по умолчанию обязано быть false'
    assert 'setChatEnterAnim(boolean value)' in cfg, 'нет сеттера'

    # B. Настройки: строка есть, привязана к конфигу, id не занят
    st = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java') + read('TMessagesProj/src/main/java/org/telegram/ui/PengramAppearanceActivity.java')
    assert 'R.string.PengramChatEnterAnim' in st, 'строка настроек не выведена'
    assert 'PengramConfig::isChatEnterAnim' in st, 'геттер не привязан'
    assert 'setChatEnterAnim(!PengramConfig.isChatEnterAnim())' in st, 'переключение не привязано'
    assert st.count('BTN_EXTRA_BASE + 19') == 1, 'id BTN_EXTRA_BASE + 19 должен быть ровно один'

    # C. Строки EN и RU на месте
    en = read('TMessagesProj/src/main/res/values/strings.xml')
    ru = read('TMessagesProj/src/main/res/values-ru/strings.xml')
    for name in ('PengramChatEnterAnim', 'PengramChatEnterAnimInfo'):
        assert f'name="{name}"' in en, f'EN: нет {name}'
        assert f'name="{name}"' in ru, f'RU: нет {name}'

    # D0. Корень дёргания аватарок при входе: окно тихого принятия раскладки
    # ника. Пока идёт переход, портал animateChange не анимирует строку
    # ника/аватарку/тему из устаревшего состояния.
    cell = read('TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java')
    assert 'pengramSilentLayoutUntil' in cell and 'pengramEnterSilentActive()' in cell, \
        'ChatMessageCell: нет окна тихого принятия раскладки ника'
    params = read('TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageTransitionParams.java')
    assert 'pengramSilentName' in params and 'ChatMessageCell.pengramEnterSilentActive()' in params, \
        'TransitionParams: гейт тихого режима на строке ника отсутствует'
    assert 'if (!pengramSilentName && cell.drawNameLayout != lastDrawNameLayout)' in params, \
        'TransitionParams: раскладка ника не гейтится окном входа'
    assert 'if (!pengramSilentName && cell.drawNameAvatar != lastDrawAvatar)' in params, \
        'TransitionParams: аватарка не гейтится окном входа'
    chat2 = read('TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java')
    assert 'ChatMessageCell.pengramSilentLayoutUntil' in chat2, \
        'ChatActivity: окно тихого принятия не продлевается кадрами перехода'

    # D. Переход чата: progress-хук читает тумблер, сброс идёт в конце перехода
    chat = read('TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java')
    for token in ('onTransitionAnimationProgress', 'applyPengramEnterAnim',
                  'resetPengramEnterAnim', 'pengramEnterAnimApplied',
                  'PengramConfig.isChatEnterAnim()', 'EASE_OUT_QUINT'):
        assert token in chat, f'ChatActivity: нет {token}'
    end_pos = chat.find('public void onTransitionAnimationEnd')
    assert end_pos != -1, 'нет onTransitionAnimationEnd'
    assert 'resetPengramEnterAnim()' in chat[end_pos:end_pos + 800], \
        'сброс анимации должен вызываться в конце перехода'
    # тумблер выключен по базе → вне перехода флаг не должен оставаться
    assert 'if (pengramEnterAnimApplied) {' in chat[end_pos:end_pos + 800]

    # D2. Плавность: удлинённое окно перехода только за тумблером,
    # штатный путь (декелерат150 мс) сохранён байт-в-байт по смыслу
    assert 'getFragmentTransitionDuration' in chat, 'ChatActivity не задаёт длительность'
    dur_pos = chat.find('public float getFragmentTransitionDuration')
    dur_region = chat[dur_pos:dur_pos + 700]
    assert dur_pos != -1 and 'return 0f' in dur_region, \
        'выключенный тумблер обязан давать штатные 0 (150 мс стока)'
    for dur in ('return 300f', 'return 340f', 'return 380f'):
        assert dur in dur_region, f'нет длительности {dur} по стилю'
    base = read('TMessagesProj/src/main/java/org/telegram/ui/ActionBar/BaseFragment.java')
    assert 'public float getFragmentTransitionDuration()' in base and \
        'return 0;' in base[base.find('getFragmentTransitionDuration'):base.find('getFragmentTransitionDuration') + 200], \
        'базовый хук обязан возвращать0 = штатные150 мс'
    layout = read('TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBarLayout.java')
    assert 'smoothCustomTransition' in layout, 'нет флага кастомного перехода'
    assert 'durationDriver.getFragmentTransitionDuration()' in layout, 'длительность не берётся из экрана'
    assert 'CubicBezierInterpolator.EASE_OUT_QUINT' in layout and \
        'decelerateInterpolator' in layout, \
        'штатная кривая декелерата должна сохраниться для выключенного тумблера'
    gate_pos = layout.find('interpolated = (smoothCustomTransition')
    assert gate_pos != -1 and 'smoothCustomTransition' in layout[gate_pos:gate_pos + 400], \
        'гейт кривой не на месте'
    assert 'decelerateInterpolator' in layout[gate_pos:gate_pos + 400], \
        'штатный путь в гейте обязан остаться'

    # E. Первый кадр стекла: hasContent у источников + guard в drawable
    iface = read('TMessagesProj/src/main/java/org/telegram/utils/glass/source/GlassSource.java')
    assert 'default boolean hasContent()' in iface, 'нет hasContent в интерфейсе'
    src = read('TMessagesProj/src/main/java/org/telegram/utils/glass/source/GlassSourceRenderNode.java')
    assert 'renderNode.hasDisplayList()' in src and 'underSource.hasContent()' in src, \
        'RenderNode-источник не сообщает содержимое'
    wrap = read('TMessagesProj/src/main/java/org/telegram/utils/glass/source/GlassSourceWrapped.java')
    assert 'sourceInternal != null && sourceInternal.hasContent()' in wrap, 'Wrapped не делегирует'
    bmp = read('TMessagesProj/src/main/java/org/telegram/utils/glass/source/GlassSourceBitmap.java')
    assert 'bitmap != null && !bitmap.isRecycled()' in bmp, 'Bitmap не сообщает содержимое'
    draw = read('TMessagesProj/src/main/java/org/telegram/ui/Components/blur3/drawable/BlurredBackgroundDrawable.java')
    assert 'Color.alpha(backgroundColor) != 255 && drawn != null && !drawn.hasContent()' in draw, \
        'нет guard первого кадра в drawable'
    # guard стоит после записи display list — содержимое подтянется без переигрыша
    guard_pos = draw.find('!drawn.hasContent()')
    record_pos = draw.find('resolveImpl()')
    assert 0 < record_pos < guard_pos, 'guard должен идти после выбора реализации (resolveImpl)'

    # F. Поисковый индекс содержит новую строку
    idx = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java')
    assert 'R.string.PengramChatEnterAnim' in idx, 'поисковый индекс не перегенерирован'

    # H. Единый мастер-клок без костылей: каскад stateless (нет сета/watcher-а),
    # аниматор списка на окно входа снят (его внутренние layout-анимации
    # имени/аватарки шли своим клоком против каскада), прогресс внутренних
    # переходов ячеек заморожен в финальном состоянии, боковой сдвиг полотна
    # (борьба с контейнером) убран, пружина — EASE_OUT_BACK на всём фрагменте.
    assert 'pengramCascadedCells' not in chat and 'pengramEnterChildWatcher' not in chat, \
        'старый stateful-каскад с сетом/watcher-ом обязан отсутствовать'
    assert 'pengramSavedItemAnimator' in chat and 'chatListView.setItemAnimator(null)' in chat, \
        'ChatListItemAnimator на окно входа не снимается'
    assert 'getTransitionParams().animateChangeProgress = 1f' in chat, \
        'внутренние переходы ячеек не замораживаются в финал на старте входа'
    assert 'EASE_OUT_BACK' in chat, 'SPRING_ZOOM обязан ехать пружинной кривой'
    assert 'fromBottom' in chat and 'localRaw' in chat, 'каскад не stateless-функция позиции'
    assert '-dp(36) * rem' not in chat and '-dp(42) * rem' not in chat, \
        'боковой рывок полотна (двойной сдвиг с контейнером) не убран'
    assert 'if (!pengramEnterAnimApplied) {' in chat, 'нет прибивки трансформов пула на бинде'

    # G. Путь отправки байт-в-байт мастерский (регрессий «мигающего текста» нет)
    require_master_parity(SEND_FILES)
    for path, mf in SEND_MARKER_FILES.items():
        text = (ROOT / path).read_text(encoding='utf-8')
        missing = [l for l in (ROOT / mf).read_text(encoding='utf-8').splitlines()
                   if l.strip() and not l.startswith('#') and l not in text]
        assert not missing, f'{path}: потеряны маркеры {mf}: {missing[:3]}'

    print('OK: тумблер входа в чат (по базе выкл) в дереве и обвязан; '
          'первый кадр стекла защищён; отправка = мастер')
    return 0


if __name__ == '__main__':
    sys.exit(main())
