#!/usr/bin/env python3
"""Pengram: свои ручные удаления не теряют метку/прозрачность, а tg://user?id= открывается.

Корень бага: обычный диалог удаления при снятой галочке «сохранить у себя»
(дефолт) ставил guardUserDeleted — и все пути (storage, canRetain, keepInChat,
UI-путь) отказывали, хотя глобальные тумблеры сохранения были включены.
Теперь без галочки ЧУЖИЕ сообщения решает глобальная политика (forgetGuard
снимает только устаревшие гарды), а СВОИ — жёсткий guardUserDeleted только
по своим id (isOut): пользователь явно удалил своё без «сохранить у себя» —
оно обязано исчезнуть, а не оставаться в чате по глобальной политике.
Жёсткое «не сохранять локально» для всех сообщений живёт отдельным
purge-путём в ChatActivity. tg://user?id=… раньше падал в unsupportedUrl —
теперь парсится в dialogId и после PengramPeerId.resolve открывает профиль.
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def main():
    alerts = read('TMessagesProj/src/main/java/org/telegram/ui/Components/AlertsCreator.java')
    chat = read('TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java')
    launch = read('TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java')
    history = read('TMessagesProj/src/main/java/org/telegram/messenger/PengramHistory.java')

    # 1. Обычный диалог: force-save остался, жёсткий guard из диалога убран.
    assert 'PengramHistory.guardSaveForMyself(currentAccount, thisDialogId, ids);' in alerts
    assert 'PengramHistory.guardSaveForMyself(currentAccount, targetDialogId, ids);' in alerts
    assert 'PengramHistory.forgetGuard(currentAccount, thisDialogId, ids);' in alerts
    assert 'PengramHistory.forgetGuard(currentAccount, targetDialogId, ids);' in alerts
    # guardUserDeleted в диалоге — ТОЛЬКО по своим id (isOut) без галочки:
    # свои удалённые без «сохранить у себя» обязаны исчезать по-настоящему,
    # а чужие по-прежнему решает глобальная политика.
    assert 'PengramHistory.guardUserDeleted(currentAccount, thisDialogId, ownIds);' in alerts
    assert 'PengramHistory.guardUserDeleted(currentAccount, targetDialogId, ownIds);' in alerts
    assert alerts.count('PengramHistory.guardUserDeleted(') == 2, \
        'guardUserDeleted в диалоге — только по своим id, не по всей выборке'
    assert 'messageObject.isOut()' in alerts and 'selectedMessage.isOut()' in alerts
    assert 'selectedValue.isOut()' in alerts

    # 2. Явный purge-путь «удалить не сохраняя локально» цел и по-прежнему жёсток.
    assert 'PengramHistory.guardUserDeleted(getCurrentAccount(), getDialogId(), ids);' in chat
    assert 'PengramHistory.purgeMessages(getCurrentAccount(), getDialogId(), ids);' in chat

    # 3. Политика удержания по-прежнему уважает guard: его ставят purge-путь
    #    и удаление СВОИХ сообщений без галочки (только по своим id, п.1).
    start = history.index('public static boolean canRetainDeletedMessage')
    body = history[start:start + 2600]
    assert 'isUserDeleted(account, dialogId, message.id)' in body
    assert 'isSaveForMyself(account, dialogId, message.id)' in body

    # 4. UI-путь живого удаления: per-id страховка keepInChat рядом с пакетной.
    assert 'PengramHistory.keepInChat(currentAccount, deletedDialogId, java.util.Collections.singletonList(mid))' in chat

    # 5. tg://user?id=… / tg://chat / tg://profile — ветка парсинга и потребления.
    assert 'url.startsWith("tg:user")' in launch
    assert 'url.startsWith("tg://chat")' in launch
    assert 'pengramOpenDialogId = org.telegram.messenger.PengramPeerId.parseDialogId(url);' in launch
    assert '} else if (pengramOpenDialogId != 0) {' in launch
    assert 'org.telegram.messenger.PengramPeerId.resolve(pengramAccount, pengramDialogId, peer -> {' in launch
    assert 'args.putLong("user_id", pengramDialogId);' in launch
    assert 'args.putLong("chat_id", -pengramDialogId);' in launch
    assert 'new ProfileActivity(args)' in launch
    assert 'R.string.PengramOpenByIdNotFound' in launch

    # 6. Повторное удаление уже помеченного «призрака» сносит его полностью:
    # диалог зовёт purgeAlreadyDeletedGhosts (НЕ прямой guardUserDeleted —
    # см. п.1), а метод сам отфильтровывает только уже помеченные id и ставит
    # им guard + purge. Первое удаление при этом по-прежнему решает политика.
    assert 'PengramHistory.purgeAlreadyDeletedGhosts(currentAccount, thisDialogId, ids);' in alerts
    assert 'PengramHistory.purgeAlreadyDeletedGhosts(currentAccount, targetDialogId, ids);' in alerts
    gstart = history.index('public static void purgeAlreadyDeletedGhosts')
    gbody = history[gstart:gstart + 2400]
    assert 'isMarkedDeleted(account, dialogId, id)' in gbody
    assert 'isBurned(account, dialogId, id)' in gbody
    assert 'guardUserDeleted(account, dialogId, ghosts);' in gbody
    assert 'purgeMessages(account, dialogId, ghosts);' in gbody
    assert 'isRealId(id)' in gbody

    print('OK: свои без галочки удаляются по-настоящему (guard только по своим id), '
          'чужие решает глобальная политика; tg://user?id=… открывает профиль по ID')


if __name__ == '__main__':
    main()
