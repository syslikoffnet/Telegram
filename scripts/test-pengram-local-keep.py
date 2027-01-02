#!/usr/bin/env python3
"""Локальная копия: ничего уже увиденного не исчезает.

Telegram стирает данные по команде сервера: бан/выход из чата удаляет диалог,
удаление сообщения — сами сообщения, отзыв сессии — аккаунт целиком. С
включённой локальной копией эти деструктивные действия пропускаются. Проверяем
все точки, где такие удаления запускаются, и то, что пользовательские удаления
(«Удалить чат») при этом не затрагиваются.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
java = root / 'TMessagesProj/src/main/java'

keep = (java / 'org/telegram/messenger/PengramLocalKeep.java').read_text()
messages = (java / 'org/telegram/messenger/MessagesController.java').read_text()
connections = (java / 'org/telegram/tgnet/ConnectionsManager.java').read_text()
settings = (java / 'org/telegram/ui/PengramSettingsActivity.java').read_text() + (java / 'org/telegram/ui/PengramPrivacyActivity.java').read_text()
storage = (java / 'org/telegram/messenger/MessagesStorage.java').read_text()
history = (java / 'org/telegram/messenger/PengramHistory.java').read_text()
chat = (java / 'org/telegram/ui/ChatActivity.java').read_text()
push = (java / 'org/telegram/messenger/PushListenerController.java').read_text()
user_config = (java / 'org/telegram/messenger/UserConfig.java').read_text()
avatar = (root / 'TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAvatarContainer.java').read_text()
dialogs_ui = (root / 'TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java').read_text()
en = (root / 'TMessagesProj/src/main/res/values/strings.xml').read_text()
ru = (root / 'TMessagesProj/src/main/res/values-ru/strings.xml').read_text()

# --- настройка ---------------------------------------------------------------
assert 'public static final String KEY_ENABLED = "localKeep";' in keep
assert 'PengramConfig.getBool(KEY_ENABLED, true)' in keep      # по умолчанию храним
assert 'public static boolean keepDialog()' in keep
assert 'public static boolean keepDeletedMessages()' in keep
assert 'public static boolean keepRevokedAccount(int account)' in keep
assert 'ConnectionsManager.native_pauseNetwork(account)' in keep
assert 'public static boolean isLocalOnly(int account)' in keep
assert 'KEY_LOCAL_ONLY_PREFIX = "localOnlyRevokedAccount_"' in keep
assert 'PengramConfig.setBool(localOnlyKey(account), true)' in keep
assert 'public static boolean restoreLocalOnlyNetwork(int account)' in keep
assert 'PengramConfig.getBool(localOnlyKey(account), false)' in keep
assert 'phone' not in keep.lower()                              # номер не трогаем
assert 'sendRequest' not in keep                                # и в сеть не ходим

# --- бан/выход: диалог остаётся, чат копируется в собственную базу ----------
import re
assert messages.count('getMessagesStorage().pengramArchiveDialog(dialog.id);') == 2
assert 'PengramLocalKeep.keepDialog() && loadType == DIALOGS_LOAD_TYPE_CACHE' in messages
assert messages.count('PengramLocalKeep.keepDialog() && loadType == DIALOGS_LOAD_TYPE_CACHE') == 3
assert 'PengramLocalKeep.isLocalOnly(currentAccount) && !fromCache' in messages
assert 'final boolean loadFromCache = localOnly || fromCache;' in messages
assert 'final boolean loadFromServer = !localOnly && queryFromServer;' in messages
assert 'Specialized views such as pinned history normally bypass loadFromCache' in messages
assert messages.count('deleteDialog(dialog.id, 0);') == 2
# каждая бан/кик-ветка: при включённой локальной копии — полная копия чата
# в собственную базу, иначе — штатное удаление диалога
guard = re.compile(
    r'if \(PengramLocalKeep\.keepLeftDialog\(\)\) \{'
    r'\s*(?://[^\n]*\n\s*)*getMessagesStorage\(\)\.pengramArchiveDialog\(dialog\.id\);'
    r'\s*\} else \{\s*deleteDialog\(dialog\.id, 0\);\s*\}'
)
assert len(guard.findall(messages)) == 2, 'ban/kick guard must archive then fall back to deleteDialog'
assert 'if (dialog != null && !PengramLocalKeep.keepDialog()) {' not in messages
assert 'if (!PengramLocalKeep.keepDialog()) {\n                                        deleteDialog(dialog.id, 3);' in messages
assert 'if (currentDialog.top_message == 0 && !PengramLocalKeep.keepDialog()) {' in messages
# флеш-снимок существует и пишет принудительно (независимо от тумблера истории)
assert 'public void pengramArchiveDialog(long dialogId)' in storage
assert 'PengramHistory.saveSavedBatch(currentAccount, list, true)' in storage

# --- удалённые сообщения остаются -------------------------------------------
# Обработку удалений локальная копия больше НЕ выключает: иначе сообщение
# остаётся в чате, но без метки «удалено» и без прозрачности. Решение
# «оставить или стереть» принимает хранилище.
assert 'PengramLocalKeep.keepDeletedMessages()' not in messages
assert 'keepInChat(currentAccount, dialogId, retainableDeleted)' in storage
assert 'canRetainDeletedMessage(currentAccount, did, message)' in storage
assert 'keepInChat(currentAccount, deletedDialogId, ids)' in chat
assert 'saveDeletedSnapshot(currentAccount, deletedDialogId, obj.messageOwner)' in chat
assert 'markDeleted(currentAccount, deletedDialogId, keptIds)' in chat
assert 'PengramLocalKeep.isLocalOnly(currentAccount)' in connections
assert 'native_resumeNetwork(account, false)' in keep
assert 'PengramLocalKeep.restoreLocalOnlyNetwork(currentAccount);' in connections
assert 'clearLocalOnly(currentAccount);' in user_config
assert 'ConnectionsManager.onLogout(accountFinal)' in push
assert 'UserConfig.getInstance(accountFinal).clearConfig();' not in push
assert 'public static boolean keepInChat(int account, long dialogId' in history
assert 'PengramLocalKeep.keepDeletedMessages() || shouldKeep(account, dialogId, ids)' in history
assert 'public static boolean marksEnabled(int account)' in history
assert 'PengramLocalKeep.keepDeletedMessages() || PengramConfig.isSavingDeleted(account)' in history
# метки живут и в хранилище, и в открытом чате; чтение не гейтится
# write-тумблерами (marksEnabled), иначе per-message галочка воскресала бы
# обычным сообщением после перезахода в чат
assert 'marksEnabled(currentAccount)' not in chat
assert 'PengramHistory.marksEnabled(currentAccount)' not in chat
assert 'notifyMarksChanged' in history
assert 'PengramHistory.addChangeListener(pengramMarksListener)' in chat
assert 'PengramHistory.removeChangeListener(pengramMarksListener)' in chat
# The offline snapshot is visible/read-only in the account title and chat surface.
assert 'R.string.PengramOfflineCopy' in dialogs_ui
assert 'R.string.PengramOfflineCopy' in avatar
assert 'R.string.PengramOfflineCopy' in chat
# офлайн-копия — на уровне диалога: заявка на вход (не участник чата) ею не является
assert 'PengramLocalKeep.isOfflineCopyDialog(currentAccount, parentFragment.getDialogId())' in avatar
assert 'PengramLocalKeep.isOfflineCopyDialog(currentAccount, getDialogId())' in chat
assert 'public static boolean isOfflineCopyDialog(int account, long dialogId)' in keep
# отзыв подтверждается живым запросом за сессию, а не душит сеть по событию натива
assert 'pengramConfirmSessionRevoked' in connections
assert 'scheduleRevocationCheck' in keep
# явное «удалить у себя» сильнее локальной копии
assert 'userDeletedGuard.containsKey(guardKey(account, dialogId, id))' in history
assert 'account + ":" + dialogId + ":" + messageId' in history

# --- пользовательские удаления не тронуты -----------------------------------
# deleteDialog(did, onlyHistory) и ветка «пользователь сам удалил чат» без охраны
assert 'public void deleteDialog(final long did, int onlyHistory) {\n        deleteDialog(did, onlyHistory, false);' in messages

# --- отозванная сессия не выкидывает из аккаунта ----------------------------
assert 'if (org.telegram.messenger.PengramLocalKeep.keepRevokedAccount(currentAccount)) {' in connections
pos_guard = connections.index('PengramLocalKeep.keepRevokedAccount(currentAccount)')
pos_clear = connections.index('accountInstance.getUserConfig().clearConfig();', pos_guard - 600)
assert pos_guard < pos_clear

# --- два раздельных тумблера: убранные чаты / недоступные группы -------------
assert 'public static final String KEY_LEFT_CHATS = "localKeepLeftChats";' in keep
assert 'public static final String KEY_UNAVAILABLE_CHATS = "localKeepUnavailableChats";' in keep
assert 'PengramConfig.getBool(KEY_LEFT_CHATS, true)' in keep
assert 'PengramConfig.getBool(KEY_UNAVAILABLE_CHATS, true)' in keep
assert 'public static boolean keepLeftDialog()' in keep
assert 'public static boolean keepUnavailableDialog()' in keep
assert 'return keepLeftDialog() || keepUnavailableDialog();' in keep
# метки недоступных групп: серверный NA -> офлайн-копия; успешная загрузка -> снята
assert 'public static void markUnavailable(int account, long dialogId)' in keep
assert 'public static void clearUnavailable(int account, long dialogId)' in keep
assert 'public static boolean isUnavailableDialog(int account, long dialogId)' in keep
assert 'PengramLocalKeep.markUnavailable(currentAccount, -channelId);' in messages
assert 'PengramLocalKeep.clearUnavailable(currentAccount, -chatId);' in messages
# checkChannelError: офлайн-копия не получает тупиковый алерт вовсе
assert 'if (PengramLocalKeep.isOfflineCopyDialog(currentAccount, -channelId)) {' in messages
# полный ресинк с сервером не сносит удержанные диалоги — ни в памяти, ни в БД
assert 'pengramKeptDialogs' in messages
assert '!pengramKeptDialogs.contains(oldDialog.id)' in messages
assert 'PengramLocalKeep.isPersistedOfflineCopy(currentAccount, did)' in storage
# холодный старт: RAM chatsDict пуст — вайпы обязаны опираться на персистентные сеты
assert 'dids.removeIf(did -> did < 0 && (PengramLocalKeep.isOfflineCopyDialog(currentAccount, did)' in storage
assert 'public static boolean isPersistedOfflineCopy(int account, long dialogId)' in keep
assert 'public static void markLeftDialog(int account, long dialogId)' in keep
assert 'public static void clearLeftDialog(int account, long dialogId)' in keep
assert 'PengramLocalKeep.markLeftDialog(currentAccount, -storedChat.id);' in messages
assert 'PengramLocalKeep.clearLeftDialog(currentAccount, did);' in messages
assert storage.count('PengramLocalKeep.isPersistedOfflineCopy(currentAccount, did)') >= 2  # overwriteChannel
assert 'PengramLocalKeep.isPersistedOfflineCopy(currentAccount, -channelId)' in storage  # markMessagesAsDeletedInternal
# само-выход/само-кик тоже архивируются вместо deleteDialog
assert messages.count('getMessagesStorage().pengramArchiveDialog(-chatId);') == 2
assert 'PengramLocalKeep.clearUnavailable(currentAccount, did);' in messages
# страховка в UI: даже если нотификация дошла, алерт не показывается
assert 'if (org.telegram.messenger.PengramLocalKeep.isOfflineCopyDialog(currentAccount, -chatId)) {' in chat
# офлайн-копия по недоступной группе не требует объекта чата (переживает рестарт)
assert 'if (keepUnavailableDialog() && isUnavailableDialog(account, dialogId)) {' in keep

# --- настройки и строки ------------------------------------------------------
assert 'items.add(checkInfo(org.telegram.messenger.PengramLocalKeep.KEY_ENABLED, true,' in settings
assert 'items.add(checkInfo(org.telegram.messenger.PengramLocalKeep.KEY_LEFT_CHATS, true,' in settings
assert 'items.add(checkInfo(org.telegram.messenger.PengramLocalKeep.KEY_UNAVAILABLE_CHATS, true,' in settings
assert 'PengramHistory.notifyMarksChanged()' in settings
assert 'getString(R.string.PengramLocalKeepHeader)' in settings
assert 'getString(R.string.PengramLocalKeepInfo)' in settings
for locale, text in (('en', en), ('ru', ru)):
    for key in ('PengramLocalKeepHeader', 'PengramLocalKeep', 'PengramLocalKeepInfo', 'PengramOfflineCopy',
                'PengramLocalKeepLeftChats', 'PengramLocalKeepLeftChatsInfo',
                'PengramLocalKeepUnavailableChats', 'PengramLocalKeepUnavailableChatsInfo'):
        assert 'name="%s"' % key in text, (locale, key)

print('local copy: ban keeps dialog, server deletions keep messages, '
      'revoked session keeps account offline: OK')
