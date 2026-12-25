#!/usr/bin/env python3
"""«Удалять для собеседника по умолчанию» работает и в группах.

Раньше preset галочки в диалоге удаления сообщений был закрыт гейтом
`chat == null` (только личка), а в диалоге удаления чата —
`!deleteChatForAllFinal` (не срабатывал у создателя группы).
Теперь: мегагруппы (ветка «только мои сообщения»), базовые группы
(обычная ветка) и создатель мегагруппы в диалоге удаления чата
получают предвключённую галочку. Вещательные каналы — без изменений.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
alerts = (root / 'TMessagesProj/src/main/java/org/telegram/ui/Components/AlertsCreator.java').read_text()

# старых личковых гейтов больше нет
assert 'chat == null && org.telegram.messenger.PengramConfig.isDeleteForPeerDefault()' not in alerts
assert 'chat == null && canDeleteInbox && org.telegram.messenger.PengramConfig.isDeleteForPeerDefault()' not in alerts

# диалог удаления сообщений: обе ветки предвключают галочку по тумблеру
assert alerts.count('if (org.telegram.messenger.PengramConfig.isDeleteForPeerDefault()) {') == 2

# диалог удаления чата: личка + мегагруппы у создателя, каналы исключены
assert '(!deleteChatForAllFinal || (chat != null && chat.megagroup))' in alerts

print('delete-for-peer-groups: OK')
