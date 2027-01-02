package org.telegram.messenger;
import org.telegram.tlgen.*;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

/**
 * Pengram: локальная копия аккаунта.
 *
 * <p>Серверные удаления чатов и сообщений не должны стирать уже полученную
 * локальную историю. Если сервер действительно отзывает сессию, аккаунт
 * остаётся доступен только для чтения из локального кэша; состояние
 * офлайн-копии сохраняется между перезапусками приложения.
 *
 * <p>Маркер локальной копии ставится не по одному событию отзыва: нативный
 * onLogout приходит и по транзиентам (пересоздание ключа при входе по файлу
 * сессии, смена бэкенда, гонка «старый logout после свежего входа»). Поэтому
 * отзыв сначала подтверждается живым запросом за сессию
 * ({@link ConnectionsManager#pengramConfirmSessionRevoked}): сеть душим только
 * когда сервер сам сказал «сессия мертва». Если сессия жива — маркер снимается
 * сам, в том числе после перезапуска с ложным маркером от старой сборки.
 * При недоступной сети выводов не делаем: проверка повторяется позже.
 */
public final class PengramLocalKeep {

    /** включена ли локальная копия (по умолчанию — да) */
    public static final String KEY_ENABLED = "localKeep";
    private static final String KEY_LOCAL_ONLY_PREFIX = "localOnlyRevokedAccount_";

    /** Идёт проверка живости сессии по слоту (антидубликат событий onLogout). */
    private static final java.util.Set<Integer> revocationChecks =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /**
     * Слоты с первым вердиктом «сессия отозвана», ожидающие подтверждения.
     * Один вердикт ничего не значит: перепривязка ключа при входе по файлу,
     * гонка домашних DC и транзиенты натива дают AUTH_KEY_UNREGISTERED на
     * секунду-другую — а цена ложного вердикта — «мёртвый» аккаунт до
     * переустановки. Маркер ставим только по двум вердиктам подряд.
     */
    private static final java.util.Set<Integer> revocationSuspects =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    private PengramLocalKeep() {
    }

    public static boolean isEnabled() {
        return PengramConfig.getBool(KEY_ENABLED, true);
    }

    private static String localOnlyKey(int account) {
        return KEY_LOCAL_ONLY_PREFIX + account;
    }

    public static void setEnabled(boolean value) {
        PengramConfig.setBool(KEY_ENABLED, value);
        if (value) {
            // Маркер мог остаться от ложного срабатывания: при включении все
            // помеченные слоты перепроверяются — живые сессии лечатся сами.
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                if (isLocalOnly(account) && UserConfig.getInstance(account).getClientUserId() != 0) {
                    scheduleRevocationCheck(account, true, 0);
                }
            }
            return;
        }
        // Turning the feature off intentionally resumes those sessions and removes
        // the persisted marker so account slots cannot remain falsely offline.
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (!isLocalOnly(account)) {
                continue;
            }
            clearLocalOnly(account, false);
            try {
                org.telegram.tgnet.ConnectionsManager.native_resumeNetwork(account, false);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /** Чаты, откуда меня выгнали или я вышел: диалог остаётся и открывается на чтение. */
    public static final String KEY_LEFT_CHATS = "localKeepLeftChats";
    /** Группы, объявленные Telegram недоступными (нарушение правил): остаются и открываются на чтение. */
    public static final String KEY_UNAVAILABLE_CHATS = "localKeepUnavailableChats";
    private static final String KEY_UNAVAILABLE_PREFIX = "localKeepUnavailableDialogs_";

    private static final java.util.Map<Integer, java.util.Set<Long>> unavailableDialogsCache = new java.util.HashMap<>();

    private static String unavailableKey(int account) {
        return KEY_UNAVAILABLE_PREFIX + account;
    }

    private static java.util.Set<Long> unavailableDialogs(int account) {
        synchronized (unavailableDialogsCache) {
            java.util.Set<Long> set = unavailableDialogsCache.get(account);
            if (set == null) {
                set = new java.util.HashSet<>();
                final String raw = PengramConfig.getStringValue(unavailableKey(account), "");
                if (raw != null && !raw.isEmpty()) {
                    for (String part : raw.split(",")) {
                        try {
                            final long did = Long.parseLong(part.trim());
                            if (did < 0) {
                                set.add(did);
                            }
                        } catch (NumberFormatException ignore) {
                        }
                    }
                }
                unavailableDialogsCache.put(account, set);
            }
            return set;
        }
    }

    private static void persistUnavailable(int account) {
        final StringBuilder sb = new StringBuilder();
        synchronized (unavailableDialogsCache) {
            final java.util.Set<Long> set = unavailableDialogsCache.get(account);
            if (set != null) {
                for (Long did : set) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(did.longValue());
                }
            }
        }
        PengramConfig.setStringValue(unavailableKey(account), sb.toString());
    }

    /** Сервер сказал CHANNEL_PUBLIC_GROUP_NA: группа недоступна, диалог помечается офлайн-копией. */
    public static void markUnavailable(int account, long dialogId) {
        if (account < 0 || dialogId >= 0) {
            return;
        }
        synchronized (unavailableDialogsCache) {
            unavailableDialogs(account).add(dialogId);
        }
        persistUnavailable(account);
    }

    /** Группа снова отвечает штатно (дифф/полная инфа загрузились) — метка снимается. */
    public static void clearUnavailable(int account, long dialogId) {
        if (account < 0 || dialogId >= 0) {
            return;
        }
        boolean changed;
        synchronized (unavailableDialogsCache) {
            changed = unavailableDialogs(account).remove(dialogId);
        }
        if (changed) {
            persistUnavailable(account);
        }
    }

    public static boolean isUnavailableDialog(int account, long dialogId) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId >= 0) {
            return false;
        }
        synchronized (unavailableDialogsCache) {
            return unavailableDialogs(account).contains(dialogId);
        }
    }

    /**
     * Диалоги, откуда мы вышли или нас выгнали (chat.left/kicked), — персистентно.
     *
     * Тот же класс защиты, что и unavailable-сет выше, но наполнение — из
     * putChat: RAM chatsDict на холодном старте пуст, а полный ресинк
     * (differenceTooLong -> resetDialogs / overwriteChannel) в этот момент
     * сносил строку диалога и все сообщения офлайн-копии: сервер левую
     * группу в список не отдаёт, восстановить взяться неоткуда. Персистентный
     * сет не зависит от RAM и переживает рестарт процесса.
     */
    private static final String KEY_LEFT_PREFIX = "localKeepLeftDialogs_";
    private static final java.util.Map<Integer, java.util.Set<Long>> leftDialogsCache = new java.util.HashMap<>();

    private static String leftKey(int account) {
        return KEY_LEFT_PREFIX + account;
    }

    private static java.util.Set<Long> leftDialogs(int account) {
        synchronized (leftDialogsCache) {
            java.util.Set<Long> set = leftDialogsCache.get(account);
            if (set == null) {
                set = new java.util.HashSet<>();
                final String raw = PengramConfig.getStringValue(leftKey(account), "");
                if (raw != null && !raw.isEmpty()) {
                    for (String part : raw.split(",")) {
                        try {
                            final long did = Long.parseLong(part.trim());
                            if (did < 0) {
                                set.add(did);
                            }
                        } catch (NumberFormatException ignore) {
                        }
                    }
                }
                leftDialogsCache.put(account, set);
            }
            return set;
        }
    }

    private static void persistLeft(int account) {
        final StringBuilder sb = new StringBuilder();
        synchronized (leftDialogsCache) {
            final java.util.Set<Long> set = leftDialogsCache.get(account);
            if (set != null) {
                for (Long did : set) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(did.longValue());
                }
            }
        }
        PengramConfig.setStringValue(leftKey(account), sb.toString());
    }

    /** Чат помечен левым/кикнутым в putChat — запоминаем для защиты при ресинках. */
    public static void markLeftDialog(int account, long dialogId) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId >= 0) {
            return;
        }
        boolean changed;
        synchronized (leftDialogsCache) {
            changed = leftDialogs(account).add(dialogId);
        }
        if (changed) {
            persistLeft(account);
        }
    }

    /** Чат снова отвечает как участие (putChat с левым флагом снятым) — метку снимаем. */
    public static void clearLeftDialog(int account, long dialogId) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId >= 0) {
            return;
        }
        boolean changed;
        synchronized (leftDialogsCache) {
            changed = leftDialogs(account).remove(dialogId);
        }
        if (changed) {
            persistLeft(account);
        }
    }

    public static boolean isLeftDialog(int account, long dialogId) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId >= 0) {
            return false;
        }
        synchronized (leftDialogsCache) {
            return leftDialogs(account).contains(dialogId);
        }
    }

    /**
     * Офлайн-копия по персистентным сетам (без RAM chatsDict/dialogs_dict):
     * единственная проверка, которой можно доверять на storage-потоке во
     * время вайпов resetDialogs/overwriteChannel. Ту ошибся — диалог и его
     * сообщения снесены навсегда: сервер их больше не отдаёт.
     */
    public static boolean isPersistedOfflineCopy(int account, long dialogId) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId >= 0) {
            return false;
        }
        if (keepUnavailableDialog() && isUnavailableDialog(account, dialogId)) {
            return true;
        }
        return keepLeftDialog() && isLeftDialog(account, dialogId);
    }

    /** чат остаётся в списке, даже если сервер считает, что мы не участники (любой из двух тумблеров) */
    public static boolean keepDialog() {
        return keepLeftDialog() || keepUnavailableDialog();
    }

    public static boolean keepLeftDialog() {
        return isEnabled() && PengramConfig.getBool(KEY_LEFT_CHATS, true);
    }

    public static boolean keepUnavailableDialog() {
        return isEnabled() && PengramConfig.getBool(KEY_UNAVAILABLE_CHATS, true);
    }

    /** удалённые на сервере сообщения остаются в переписке */
    public static boolean keepDeletedMessages() {
        return isEnabled();
    }

    /**
     * Этот диалог — офлайн-копия: либо весь аккаунт в локальном режиме, либо
     * сервер больше не считает нас участником этого чата (выгнали/вышли), а
     * строка диалога удержана локальной копией. Чаты, в которые мы никогда не
     * вступали и заявки на которые ещё не одобрены, сюда НЕ попадают: у них
     * нет строки диалога, и там работает штатная логика вступления.
     */
    public static boolean isOfflineCopyDialog(int account, long dialogId) {
        if (!isEnabled() || dialogId == 0 || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return false;
        }
        if (isLocalOnly(account)) {
            return true;
        }
        if (dialogId > 0) {
            return false;
        }
        final MessagesController controller = MessagesController.getInstance(account);
        if (keepUnavailableDialog() && isUnavailableDialog(account, dialogId)) {
            // Персистентный сет самодостаточен: сет чистится при ручном
            // удалении диалога и при успешной загрузке, RAM-строка в момент
            // ресинка может отсутствовать — требовать её нельзя.
            return true;
        }
        if (!keepLeftDialog()) {
            return false;
        }
        final TLGen_Chat chat = controller.getChat(-dialogId);
        if (chat == null) {
            // Холодный RAM (ресинк после рестарта): опираемся на персистентный левый сет.
            return isLeftDialog(account, dialogId) && controller.getDialog(dialogId) != null;
        }
        if (!ChatObject.isNotInChat(chat)) {
            return false;
        }
        return controller.getDialog(dialogId) != null;
    }

    /**
     * Сессия отозвана (событие натива). Возвращает true, если ответственность
     * за слот мы взяли: штатный logout пропускается, а подтверждение отзыва
     * запросом к серверу решает, душить ли сеть маркером локальной копии.
     * Возвращает false только когда фича выключена или слот пуст — тогда
     * работает штатный выход из аккаунта.
     */
    public static boolean keepRevokedAccount(int account) {
        if (!isEnabled() || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT
                || UserConfig.getInstance(account).getClientUserId() == 0) {
            return false;
        }
        if (PengramSessionLogin.isImporting(account)) {
            // Идёт вход по файлу сессии (или только что завершился): событие
            // отзыва старого ключа к живому слоту отношения не имеет, а его
            // дальнейшую судьбу ведёт поток импорта.
            return true;
        }
        if (isLocalOnly(account)) {
            // Раньше здесь сеть просто душилась повторно — и на этом всё:
            // ложный маркер жил до перезапуска (а пробы бывают недоступны и
            // после него). Теперь каждое событие отзыва запускает живую
            // перепроверку: она разбудит сеть для пробы и снимет маркер,
            // если сессия на самом деле жива.
            scheduleRevocationCheck(account, true, 0);
            return true;
        }
        scheduleRevocationCheck(account, false, 0);
        return true;
    }

    /**
     * Ручная перепроверка из интерфейса офлайн-копии: снимаем маркер, сеть
     * возобновляем; если сервер подтвердит отзыв — слот снова станет копией.
     */
    public static void retryRevokedAccount(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        clearLocalOnly(account, true);
        scheduleRevocationCheck(account, false, 0);
    }

    /**
     * Проверка живости сессии с отсрочкой и повторами при недоступной сети.
     * alreadyMarked — слот уже был помечен (старт приложения, ручная проверка):
     * если подтвердить живость не удалось из-за сети, старый маркер не снимаем.
     */
    private static void scheduleRevocationCheck(final int account, final boolean alreadyMarked, final int attempt) {
        scheduleRevocationCheck(account, alreadyMarked, attempt, attempt == 0 ? 2500 : 30000);
    }

    private static void scheduleRevocationCheck(final int account, final boolean alreadyMarked, final int attempt, final long delayMs) {
        synchronized (revocationChecks) {
            if (!revocationChecks.add(account)) {
                return;
            }
        }
        AndroidUtilities.runOnUIThread(() -> {
            try {
                // Маркер мог переживать паузу сети (рестарт, исчерпанные повторы):
                // пробный запрос обязан физически уйти, иначе вердикт не получить
                // никогда. Сеть будим, маркер до вердикта не снимаем — интерфейс
                // продолжит показывать офлайн-копию, а подтверждённый отзыв
                // заново поставит паузу.
                if (isLocalOnly(account)) {
                    try {
                        org.telegram.tgnet.ConnectionsManager.native_resumeNetwork(account, false);
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
                ConnectionsManager.getInstance(account).pengramConfirmSessionRevoked(result -> {
                    synchronized (revocationChecks) {
                        revocationChecks.remove(account);
                    }
                    if (result != null && result.intValue() == 1) {
                        final boolean suspect;
                        synchronized (revocationSuspects) {
                            suspect = revocationSuspects.contains(account);
                        }
                        if (!alreadyMarked && !isLocalOnly(account) && !suspect) {
                            // Первый вердикт «отозвана» по ещё не помеченному
                            // слоту. Не хороним аккаунт по одному событию:
                            // подтверждаем второй пробой через 15 секунд.
                            // Сеть в это время не душим — живой аккаунт
                            // продолжает работать как обычно.
                            synchronized (revocationSuspects) {
                                revocationSuspects.add(account);
                            }
                            scheduleRevocationCheck(account, false, 0, 15000);
                            return;
                        }
                        synchronized (revocationSuspects) {
                            revocationSuspects.remove(account);
                        }
                        // Сервер дважды сказал «сессия мертва» (или маркер уже
                        // стоял): слот уходит в локальную копию.
                        if (isEnabled() && !PengramSessionLogin.isImporting(account)
                                && UserConfig.getInstance(account).getClientUserId() != 0) {
                            PengramConfig.setBool(localOnlyKey(account), true);
                            try {
                                org.telegram.tgnet.ConnectionsManager.native_pauseNetwork(account);
                            } catch (Throwable e) {
                                FileLog.e(e);
                            }
                            notifyLocalOnlyChanged(account);
                            // Периодическая перепроверка, пока жив процесс:
                            // если вердикт всё же был ложным или сессию
                            // восстановили новым входом, аккаунт оживёт сам,
                            // без переустановки и перезахода.
                            scheduleRevocationCheck(account, true, 0, 300000);
                        }
                    } else if (result != null && result.intValue() == 0) {
                        // Сессия жива: ложный маркер (если был) снимается сам.
                        synchronized (revocationSuspects) {
                            revocationSuspects.remove(account);
                        }
                        if (alreadyMarked || isLocalOnly(account)) {
                            clearLocalOnly(account, true);
                        }
                    } else if (attempt < 5) {
                        // Сеть недоступна — выводов не делаем, повторяем позже.
                        scheduleRevocationCheck(account, alreadyMarked, attempt + 1);
                    } else {
                        synchronized (revocationSuspects) {
                            revocationSuspects.remove(account);
                        }
                        if (alreadyMarked && isLocalOnly(account)) {
                            // Опровергнуть старый маркер не смогли — сеть снова
                            // на паузе, но это не приговор: повторяем пробу
                            // через пять минут, пока жив процесс. Раньше после
                            // исчерпания повторов аккаунт оставался «мёртвым»
                            // до следующего запуска.
                            try {
                                org.telegram.tgnet.ConnectionsManager.native_pauseNetwork(account);
                            } catch (Throwable e) {
                                FileLog.e(e);
                            }
                            scheduleRevocationCheck(account, true, 0, 300000);
                        }
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                synchronized (revocationChecks) {
                    revocationChecks.remove(account);
                }
            }
        }, delayMs);
    }

    /** Re-check the persisted marker after process restart/native re-init: never pause on faith again. */
    public static boolean restoreLocalOnlyNetwork(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return false;
        }
        if (!isEnabled()) {
            clearLocalOnly(account, false);
            return false;
        }
        if (!isLocalOnly(account) || UserConfig.getInstance(account).getClientUserId() == 0) {
            return false;
        }
        scheduleRevocationCheck(account, true, 0);
        return true;
    }

    /** Clear the marker when the slot is intentionally logged out or reused. */
    public static void clearLocalOnly(int account, boolean resumeNetwork) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        PengramConfig.setBool(localOnlyKey(account), false);
        if (resumeNetwork) {
            try {
                org.telegram.tgnet.ConnectionsManager.native_resumeNetwork(account, false);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        notifyLocalOnlyChanged(account);
    }

    /** Compatibility overload for account-reset call sites that must not resume a revoked session. */
    public static void clearLocalOnly(int account) {
        clearLocalOnly(account, false);
    }

    /** аккаунт работает только с локальными данными */
    public static boolean isLocalOnly(int account) {
        return account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT
                && PengramConfig.getBool(localOnlyKey(account), false);
    }

    private static void notifyLocalOnlyChanged(int account) {
        try {
            NotificationCenter.getInstance(account)
                    .postNotificationName(NotificationCenter.didUpdateConnectionState);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
