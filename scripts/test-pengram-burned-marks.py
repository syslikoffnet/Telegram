#!/usr/bin/env python3
"""Метка «сожжено» для одноразового медиа и значок удалёнки у once-призраков.

1) Призраки одноразового медиа удерживаются тумблером «сохранять
   одноразовые» независимо от архива удалёнок/локальной копии, но чтение
   меток (marksEnabled) этот тумблер не учитывало: строка и метка в базе
   были, а после перезахода в чат pengramApplyDeletedState при
   enabled=false насильно сбрасывал pengramDeleted — сообщение выглядело
   обычным, без значка и затухания.
2) У сожжённого медиа (кнопка «Сжечь» / сервер сжёг после просмотра, а
   приватная копия жива) нужен собственный значок огня там, где раньше был
   значок удалёнки, — и он обязан переживать перезаход в чат.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
java = root / 'TMessagesProj/src/main/java'

history = (java / 'org/telegram/messenger/PengramHistory.java').read_text()
config = (java / 'org/telegram/messenger/PengramConfig.java').read_text()
storage = (java / 'org/telegram/messenger/MessagesStorage.java').read_text()
chat = (java / 'org/telegram/ui/ChatActivity.java').read_text()
cell = (java / 'org/telegram/ui/Cells/ChatMessageCell.java').read_text()
msgobj = (java / 'org/telegram/messenger/MessageObject.java').read_text()

# --- 1. marksEnabled учитывает сохранение одноразовых -------------------------
body = history.split('public static boolean marksEnabled', 1)[1].split('}', 1)[0]
assert 'PengramConfig.isKeepingOnceMedia()' in body, \
    'marksEnabled не учитывает одноразовые — призраки теряют значок после перезахода'

# --- 2. отдельная таблица меток «сожжено» (v9) --------------------------------
assert 'DB_VERSION = 9' in history
assert 'TABLE_BURNED = "burned_marks"' in history
assert 'createV9(db)' in history and 'if (oldVersion < 9)' in history
assert 'public static void markBurned' in history
assert 'public static boolean isBurned' in history
assert 'public static void loadBurnedMarks' in history
assert 'public static boolean burnedLoaded' in history

# --- 3. чистки не оставляют висячих меток сожжённого --------------------------
assert history.count('TABLE_BURNED') >= 5, \
    'burned_marks обязаны чиститься во всех путях сброса (clearMarks/clearAccount/purge/clear)'

# --- 4. источники отметки: кнопка «Сжечь» и восстановление сожжённого сервером -
assert 'PengramHistory.markBurned(getCurrentAccount(), messageObject.getDialogId(), ids)' in chat
assert 'messageObject.pengramBurned = true' in chat
assert 'PengramHistory.markBurned(currentAccount, MessageObject.getDialogId(message)' in storage

# --- 5. состояние в чате: значок применяется и переживает перезаход ------------
assert 'public boolean pengramBurned' in msgobj
assert 'PengramHistory.isBurned(currentAccount, dialog_id, message.getId())' in chat
assert 'PengramHistory.loadBurnedMarks(currentAccount, dialog_id' in chat
assert 'message.pengramDeleted || message.pengramBurned' in chat  # приватная копия медиа

# --- 6. ячейка: огонь между удалёнкой и «изменено» ------------------------------
assert 'getBurnedMarkIcon()' in cell
assert 'R.drawable.pengram_mark_fire' in config
del_i = cell.index('getDeletedMarkIcon()')
burn_i = cell.index('getBurnedMarkIcon()')
edit_i = cell.index('getEditedMarkIconRes()', del_i)
assert del_i < burn_i < edit_i, 'приоритет значков: удалёнка > сожжено > изменено'

print('OK: сожжённое медиа помечается огнём и переживает перезаход в чат')
