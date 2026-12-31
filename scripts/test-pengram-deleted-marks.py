#!/usr/bin/env python3
"""Метка «удалено» и прозрачность: удаление обязано доходить до чата.

Тестер сообщил: на beta 9 удалённые сообщения не получают ни значка, ни
прозрачности, хотя настройка включена, и перезапуск не помогает. Причина была
в том, что включённая по умолчанию локальная копия выключала разбор
updateDeleteMessages/updateDeleteChannelMessages целиком: сообщение оставалось
в чате, но метка никогда не ставилась и не сохранялась.

Здесь проверяется весь путь удаления: приём апдейта, решение «оставить»,
запись меток, чтение меток при открытии чата и мгновенная перерисовка.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
java = root / 'TMessagesProj/src/main/java'

controller = (java / 'org/telegram/messenger/MessagesController.java').read_text()
storage = (java / 'org/telegram/messenger/MessagesStorage.java').read_text()
history = (java / 'org/telegram/messenger/PengramHistory.java').read_text()
chat = (java / 'org/telegram/ui/ChatActivity.java').read_text()
cell = (java / 'org/telegram/ui/Cells/ChatMessageCell.java').read_text()
settings = (java / 'org/telegram/ui/PengramSettingsActivity.java').read_text()

# --- 1. апдейт об удалении разбирается всегда --------------------------------
assert 'TLGen_Update_updateDeleteMessages' in controller
assert 'TLGen_Update_updateDeleteChannelMessages' in controller
assert 'PengramLocalKeep.keepDeletedMessages()' not in controller, \
    'локальная копия снова выключает разбор удалений'
assert controller.count('deletedMessages.put(0, arrayList)') == 1
assert controller.count('deletedMessages.put(dialogId, arrayList)') == 1

# --- 2. хранилище решает судьбу сообщения -----------------------------------
assert 'PengramHistory.keepInChat(currentAccount, dialogId, retainableDeleted)' in storage
assert 'retainableDeleted = pengramSaveDeleted(dialogId, messages, onceRetainedDeleted);' in storage
assert 'PengramHistory.canRetainDeletedMessage(currentAccount, did, message)' in storage
assert 'PengramConfig.isSavingDeleted(currentAccount)' in storage       # архив по настройке
assert 'PengramLocalKeep.keepDeletedMessages()' in storage              # снимок остаётся в чате
assert 'final boolean archived = archivable && (forceSave || saveArchive' in storage
assert 'final byte[] snapshot = (archivable || retainAny) ? PengramHistory.serialize(message) : null;' in storage
assert 'if (snapshot != null && (archived || keepVisible || retainAny))' in storage
assert 'if (snapshot != null && retainAny) {' in storage
assert 'messages = deleteNormally;' in storage, 'mixed safe/unsafe batches must delete unsafe messages normally'
assert 'PengramHistory.markDeleted(currentAccount, marksByDialog.keyAt(a)' not in storage

# --- 3. метка нужна и локальной копии, и слежке ------------------------------
assert 'public static boolean keepInChat(int account' in history
assert 'PengramLocalKeep.keepDeletedMessages() || shouldKeep(account, dialogId, ids)' in history
assert 'public static boolean marksEnabled(int account)' in history
assert 'PengramLocalKeep.keepDeletedMessages() || PengramConfig.isSavingDeleted(account)' in history
# явное «удалить у себя» сильнее любой настройки
idx_guard = history.index('public static boolean keepInChat')
idx_user = history.index('userDeletedGuard.containsKey(guardKey(account, dialogId, id))', idx_guard)
assert idx_guard < idx_user

# --- 4. прочитанные метки не путаются с «появившимися на лету» ---------------
assert 'marksLoadedDialogs' in history
assert 'marksLoadedDialogs.contains(marksKey(account, dialogId))' in history
assert 'marksLoadedDialogs.add(key)' in history
assert 'accountMarks(account).indexOfKey(dialogId) >= 0' not in history
# новая метка дочитывает старые, а не прячет их
idx_del = history.index('public static void markDeleted')
idx_insert = history.index('insertDeletedMark(db, account, dialogId, id)', idx_del)
idx_publish = history.index('publishDeletedMark(account, dialogId, id)', idx_insert)
assert idx_del < idx_insert < idx_publish
assert 'hasDeletedSnapshot(account, dialogId, id)' in history.split('public static void markDeleted', 1)[1].split('public static', 1)[0]
assert 'if (action == ACTION_DELETED && data == null) return;' in history
assert 'Только после COMMIT' in history and 'publishDeletedMark(account, dialogId, messageId)' in history
assert 'PengramHistory.markDeleted(currentAccount, marksByDialog.keyAt(a)' not in storage
assert history.index('notifyMarksChanged()', idx_publish) > idx_publish
publish = history.split('private static void publishDeletedMark', 1)[1].split('    /**', 1)[0]
assert 'set.add(id)' in publish and 'loadMarks(account, dialogId, null)' in publish
# loadMarks объединяет прочитанное с уже имеющимся, а не вытесняет
idx_load = history.index('public static void loadMarks')
assert 'set.addAll(existing);' in history[idx_load:]
assert 'accountMarks(account).put(dialogId, set);' in history[idx_load:]

# --- 5. открытый чат перекрашивается сам ------------------------------------
# Чтение меток НЕ гейтится marksEnabled (write-тумблерами): галочка
# «сохранить для себя» ставит метку мимо них, и после перезахода в чат
# призрак обязан читаться по кэшу даже при выключенных тумблерах.
assert 'PengramHistory.marksEnabled(currentAccount)' not in chat
assert 'PengramHistory.addChangeListener(pengramMarksListener)' in chat
assert 'PengramHistory.removeChangeListener(pengramMarksListener)' in chat
assert 'private void pengramRefreshMarkedCells()' in chat
assert 'pengramApplyDeletedState(message, cell);' in chat
assert 'PengramHistory.notifyMarksChanged()' in settings

# --- 6. сама отрисовка: значок у времени и прозрачность 0.55 -----------------
assert 'PENGRAM_DELETED_ALPHA = 0.55f' in cell
assert 'private boolean pengramFaded()' in cell
assert 'public void pengramUpdateFade()' in cell
assert 'PengramConfig.getDeletedMarkIcon()' in cell
assert 'PENGRAM_MARK_SCALE' in cell
start = cell.index('public void setMessageObject(MessageObject messageObject,')
end = cell.index('private boolean frozen;', start)
assert 'pengramUpdateFade();' in cell[start:end], 'ячейка забывает пересчитать прозрачность при привязке'

print('deleted marks: update -> keepInChat -> marks -> cache -> repaint, '
      'no restart and no re-entering the chat: OK')
