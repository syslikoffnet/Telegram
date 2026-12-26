#!/usr/bin/env python3
"""Pengram: призраки (локально удержанные удалённые) больше не «живые».

Раньше удержанное сообщение рендерилось с флагом pengramDeleted, но все
живые действия оставались доступны: правка и пересылка уходили на сервер
за сообщением, которого там нет (заведомо падали), ответ на призрака с
медиа уходил с мёртвым reply_to (decorate выходил на пустом params.message),
а призраки без метки в таблице меток вообще не помечались удалёнными.
Теперь: canEdit*/canForward исключают призраков; loadMarks долечивает
метки из архива; decorate работает и для caption, и всегда снимает
нативный ответ на мёртвый id при включённой фиче.
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    mo = read('TMessagesProj/src/main/java/org/telegram/messenger/MessageObject.java')
    hist = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java')
    reply = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramDeletedReply.java')

    # 1. Правка призрака не предлагается (меню, action-mode, жест).
    assert 'return !pengramDeleted && !pengramArchived && !isEphemeralAndNotWelcome()' in mo
    assert 'return !pengramDeleted && !pengramArchived && canEditMessageAnytime(currentAccount, messageOwner, chat);' in mo

    # 2. Пересылка призрака запрещена на уровне объекта (копия «от своего
    #    лица» — отдельный путь Pengram и canForwardMessage не использует).
    assert 'public boolean canForwardMessage() {\n        if (pengramDeleted || pengramArchived) return false;' in mo

    # 3. Самолечение меток в loadMarks: id добираются из архива и
    #    дописываются в таблицу меток. data IS NOT NULL НЕ требуем:
    #    у до-v3 призраков снимок отсутствует, но строка action=0
    #    доказывает удаление (контент — из базы Telegram).
    assert '"SELECT DISTINCT message_id FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND action = ?"' in hist
    assert 'AND data IS NOT NULL"' not in hist.split("SELECT DISTINCT message_id")[1].split("\n")[0]
    assert 'db.insertWithOnConflict(TABLE_MARKS, null, mark, SQLiteDatabase.CONFLICT_REPLACE);' in hist
    assert '!isUserDeleted(account, dialogId, mid)' in hist

    # 4. decorate: медиа больше не выходит на раннем return по пустому
    #    message; цитата клеится в caption; нативный ответ снят всегда.
    assert 'if (TextUtils.isEmpty(params.message)) {\n                return;' not in reply
    assert 'params.caption = prefix + holder;' in reply
    assert 'final String holder = textMode ? params.message : params.caption;' in reply
    assert 'params.replyToMsg = null;' in reply
    assert 'params.replyQuote = null;' in reply
    # run414-пины детекта удалённости сохранены
    assert 'PengramHistory.isMarkedDeleted(target.currentAccount, params.peer, target.getId())' in reply

    print('PASS test-pengram-ghost-actions')


if __name__ == '__main__':
    main()
