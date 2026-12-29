#!/usr/bin/env python3
"""Pengram: «Создать цитату» не может зависнуть на вечном спиннере.

Рендер всех путей цитаты (show/sticker/refreshPreview) идёт на общей
globalQueue; если фоновый шаг не вернётся (зависшая очередь, нативный
декодер), раньше спиннер/статус оставались навсегда. Теперь у каждого
пути есть watchdog на RENDER_WATCHDOG_MS: по истечении — cancelled +
dismiss + ошибка (опоздавший результат отбрасывается), а сбой чистки
в finally не пропускает пост завершения. Плюс пин починки компиляции
пикера аккаунтов (org.telegram.tl не существует — есть tgnet).
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    quote = read('TMessagesProj/src/main/java/org/telegram/ui/Components/PengramQuoteMaker.java')
    settings = read('TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java') + read('TMessagesProj/src/main/java/org/telegram/ui/PengramPrivacyActivity.java')

    # 1. Watchdog объявлен и используется во всех трёх путях.
    assert 'private static final long RENDER_WATCHDOG_MS = 30_000L;' in quote
    uses = quote.count('}, RENDER_WATCHDOG_MS);')
    assert uses >= 3, f'watchdog должен стоять в show/sticker/refreshPreview, найдено {uses}'

    # 2. Основной путь: watchdog ставит cancelled (опоздавший результат
    #    отбросится) и показывает ошибку рендера.
    assert 'error(chat, R.string.PengramQuoteRenderError);' in quote
    assert 'error(chat, R.string.PengramQuoteStickerError);' in quote

    # 3. Чистка в finally обёрнута: её сбой не убьёт пост завершения.
    assert 'catch (Throwable cleanupError)' in quote

    # 4. Refresh превью: по таймауту версия инвалидируется, rendering сброшен.
    assert 'version.incrementAndGet();' in quote
    assert 'R.string.PengramQuoteUpdateFailed' in quote

    # 5. Компиляция настроек: неверного пакета org.telegram.tl больше нет.
    assert 'org.telegram.tl.' not in settings
    assert 'final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();' in settings
    assert 'final TLRPC.User user = UserConfig.getInstance(acc).getCurrentUser();' in settings
    assert 'builder.setCustomView(layout);' not in settings, \
        'Telegram AlertDialog.Builder не имеет setCustomView(View) — только setView'
    assert 'R.drawable.msg_ok' not in settings, 'drawable msg_ok не существует — галочка account_check'

    print('OK: цитата не висит вечно (watchdog x3 + защищённый finally), '
          'пикер аккаунтов компилируется (tgnet TLRPC)')


if __name__ == '__main__':
    main()
