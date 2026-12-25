#!/usr/bin/env python3
"""Pengram: экран «посмотреть удалёнки» не может открыться немой пустотой.

Загрузка истории шла на общей фоновой очереди приложения (один поток на
всё): долгая задача на ней (рендер цитаты, бэкап) блокировала чтение
навсегда, а emptyView стартовал скрытым — экран оставался «чисто пустым»
без единого текста. Теперь у экрана собственный исполнитель загрузки,
emptyView показывает «Loading...» с самого старта (applyEntries и ветка
ошибки перепишут текст/видимость по завершении), а каждая завершённая
загрузка пишется в лог. Плюс пин знака channelId в pinned-режиме:
callee ждёт положительный channel_id (сравнивает с -dialog_id).
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    act = read('TMessagesProj/src/main/java/org/telegram/ui/PengramHistoryChatActivity.java')
    chat = read('TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java')

    # 1. Загрузка — на собственном исполнителе экрана, не на общей очереди.
    assert 'private static final java.util.concurrent.ExecutorService LOAD_EXECUTOR =' in act
    assert 'Executors.newSingleThreadExecutor' in act
    assert 'LOAD_EXECUTOR.execute(() -> {' in act
    assert '.globalQueue.postRunnable(' not in act

    # 2. Немой пустоты на старте больше нет: видно состояние загрузки.
    assert 'emptyView.setText(getString(R.string.Loading));' in act
    assert 'emptyView.setVisibility(View.VISIBLE);' in act

    # 3. Завершённая загрузка логируется (entries — главный диагностический сигнал).
    assert 'pengram history loaded: dialogId=' in act

    # 4. Финальное пустое состояние по-прежнему ставит applyEntries.
    assert 'R.string.PengramHistoryEmpty' in act
    assert 'emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);' in act

    # 5. Pinned-режим: вызывающий передаёт положительный channel_id.
    assert 'processDeletedMessages(ids, ChatObject.isChannel(currentChat) ? -dialog_id : 0, false);' in chat
    assert 'processDeletedMessages(ids, ChatObject.isChannel(currentChat) ? dialog_id : 0, false);' not in chat

    print('PASS test-pengram-history-load-executor')


if __name__ == '__main__':
    main()
