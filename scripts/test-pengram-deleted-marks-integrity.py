#!/usr/bin/env python3
"""Pengram: целостность цепочки «удалённое сообщение».

Покрывает фикс «удалённые отображаются как обычные»:
1. Читающая сторона (loadMarks/самолечение/reconcile) принимает строки
   ACTION_DELETED без сериализованного снимка (data IS NULL): сама строка
   доказывает удаление, контент берётся из базы Telegram. Пишущая сторона
   (hasDeletedSnapshot для новых меток) остаётся строгой.
2. Обрезка архива (лимит записей / срок хранения) никогда не вырезает
   строки удалённых сообщений с живой меткой — иначе призрак в базе
   Telegram «оживает» обычным сообщением.
3. clear()/deleteEntry()/purgeMessages() каскадно удаляют строки-призраки
   из базы Telegram (guard + cacheOnly), а не отпускают их в чат обычными.
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def read(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8") as f:
        return f.read()


def main():
    hist = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java")

    # 1. Читающая сторона: таблица меток авторитетна сама по себе (без
    # JOIN на снимок — он терял метки, записанные storage раньше снимка,
    # и призрак воскресал обычным); heal по снимкам — второй источник.
    assert '"SELECT m.message_id FROM " + TABLE_MARKS + " m WHERE m.account = ? AND m.dialog_id = ?"' in hist
    assert '"SELECT DISTINCT message_id FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND action = ?"' in hist
    assert "h.message_id=deleted_marks.message_id AND h.action=0)" in hist
    # Пишущая сторона осталась строгой: новую метку без снимка не ставим,
    # но и не дропаем молча — markDeleted повторяется с растущим бэкоффом
    # до ~2 минут (снимок может ехать за батчами истории в единственном
    # executor-е), а loadMarks перезапускает heal по кулдауну при перезаходе.
    assert "AND data IS NOT NULL LIMIT 1" in hist
    assert "missingSnapshot" in hist and "markDeletedAttempt" in hist

    # 2. Обрезка архива щадит строки удалённых с живой меткой.
    assert hist.count("AND NOT (action = 0 AND EXISTS (SELECT 1 FROM \" + TABLE_MARKS + \" m\"") == 2

    # 3. Каскад при ручных чистках: guard + cacheOnly-удаление из базы Telegram.
    assert "private static void cascadeDeleteGhosts" in hist
    assert "guardUserDeleted(account, e.getKey(), e.getValue())" in hist
    assert "controller.deleteMessages(e.getValue(), null, null, e.getKey(), 0, false, 0, true)" in hist
    assert hist.count("cascadeDeleteGhosts(account, ghostPairs)") == 3
    assert hist.count("collectDeletedPairs(db,") == 3
    # Каскад только после коммита чистки и пересоздания кэша меток.
    assert hist.index("cascadeDeleteGhosts(account, ghostPairs)") > hist.index("forgetCommittedMarks(account, dialogId)")

    # 4. Список диалогов/поиск: DialogCell помечает призрака ТОЛЬКО по кэшу
    #    меток и префиксует подзаголовок мусоркой. loadMarks из горячего пути
    #    бинда дёргать нельзя: кики flooding'ат единственный executor и
    #    душат вход в чат (регрессия сборки 621).
    cell = read("TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java")
    assert "pengramDeletedPrefix(stringBuilder, restrictionReason)" in cell
    assert cell.count("return pengramDeletedPrefix(stringBuilder, restrictionReason);") == 2
    assert "message.pengramDeleted = true;" in cell
    assert "loadMarks(currentAccount, msgDid, null)" not in cell

    # 5. Heal вставляет метки пакетно, без COUNT-проверки на строку.
    heal = hist.split("final java.util.HashSet<Integer> healed", 1)[1].split("boolean published", 1)[0]
    assert "insertWithOnConflict(TABLE_MARKS" in heal
    assert "insertDeletedMark(db, account, dialogId, mid)" not in heal

    # 6. Живое удаление в открытом чате: флаг не сносится промахом кэша
    #    (sticky-true), иначе призрак мерцает «удалено/обычное», пока метка
    #    долетает в кэш через executor. Понижение — только при выключённой фиче.
    chat = read("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
    assert "if (deleted || (known && !enabled)) {" in chat
    assert "if (burned || (burnedKnown && !enabled)) {" in chat
    assert "if (deleted || known) {" not in chat
    # Перерисовка видимых ячеек — только изменившихся (анти-лаг на синк-волнах).
    assert "            pengramApplyDeletedState(message, cell);\n            cell.forceResetMessageObject();" not in chat
    refresh = chat.split("private void pengramRefreshMarkedCells()", 1)[1].split("private final Runnable pengramMarksListener", 1)[0]
    assert "if (message.pengramDeleted != wasDeleted || message.pengramBurned != wasBurned) {" in refresh

    # 7. Реакции на призраке запрещены, закреплённый призрак прозрачен
    #    и пинбар обновляется после загрузки меток при входе в чат.
    assert "if (primaryMessage.pengramDeleted || primaryMessage.pengramArchived)" in chat
    assert "pengramPinnedAlpha" in chat and "PENGRAM_DELETED_ALPHA" in chat
    assert "updatePinnedMessageView(false);" in chat.split("final Runnable refreshMarksUi", 1)[1].split("loadMarks(currentAccount, dialog_id", 1)[0]

    # 8. Анти-лаг: generation-retry в загрузчиках ограничен попытками (был
    #    безлимитный спин на 50мс), после исчерпания — cooldown, иначе кики
    #    слушателя на каждое сохранение долбят БД и перерисовывают чат вечно.
    #    refreshMarksUi коалесцируется в одну перерисовку на пачку done.
    assert "marksLoadCooldownUntil" in hist and "burnedLoadCooldownUntil" in hist
    assert "loadMarks(account, dialogId, null), 50)" not in hist
    assert "loadBurnedMarks(account, dialogId, null), 50)" not in hist
    assert "refreshMarksUiPosted" in chat

    # 9. Перерисовка видимых ячеек троттлится (250 мс, коалесценция): общий
    #    слушатель fires на каждое сохранение, без лимита проход по ячейкам
    #    топит главный поток и forceReset рвёт анимацию GIF. Синк флага
    #    продублирован на входе бинда ячейки — иначе пути мимо adapter-apply
    #    и measureTime рисовали призрак обычным сообщением.
    assert "pengramRefreshMarkedCellsNow" in chat and "pengramRefreshMarksPosted" in chat
    msgcell = read("TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java")
    assert "messageObject.getDialogId(), messageObject.getId())) {" in msgcell
    assert "messageObject.pengramDeleted = true;" in msgcell.split("public void setMessageObject(MessageObject messageObject,", 1)[1].split("private boolean frozen;", 1)[0]

    # 10. Чтение меток не гейтится marksEnabled (write-тумблерами удержания):
    #     галочка «сохранить для себя» ставит метку мимо них, и после
    #     перезахода в чат призрак обязан читаться по кэшу даже при
    #     выключенных тумблерах. Раньше гейты в apply/синках/киках делали
    #     его обычным сообщением (живой флаг хука это маскировал).
    assert "marksEnabled(currentAccount)" not in chat
    assert "marksEnabled(currentAccount)" not in msgcell
    dcell = read("TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java")
    assert "marksEnabled(currentAccount)" not in dcell
    assert "enabled = chatMode == MODE_DEFAULT;" in chat
    assert "known = mainLoaded && msgLoaded;" in chat

    # 5. Метка не теряется после перезахода (каналы/группы/личка):
    # heal перезапускается по кулдауну 15с вместо «один раз за процесс»,
    # окно повторов метки широкое, а канальный оверлоад storage удерживает
    # призраков и исключает их из DELETE (раньше сносил строку безусловно).
    storage = read("TMessagesProj/src/main/java/org/telegram/messenger/MessagesStorage.java")
    assert "marksLoadCooldownUntil.put(key, System.currentTimeMillis() + 15000L)" in hist
    assert "300L << attempt" in hist and "attempt < 10" in hist
    assert "pengramRetainDeletedChannelMessage" in storage
    assert "AND mid NOT IN (" in storage
    assert '"SELECT uid, data, read_state, out, mention, mid FROM messages_v2 WHERE uid = %d AND mid <= %d"' in storage

    print("PASS test-pengram-deleted-marks-integrity")


if __name__ == "__main__":
    main()
