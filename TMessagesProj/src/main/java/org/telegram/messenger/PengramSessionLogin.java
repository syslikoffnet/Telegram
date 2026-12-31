package org.telegram.messenger;
import org.telegram.tlgen.*;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.security.MessageDigest;

/**
 * Pengram: вход в аккаунт по готовой сессии из файла.
 *
 * <p>Ключ авторизации — это и есть сессия. Так же поступают Telethon, Pyrogram
 * и сам Telegram Desktop: файл кладёт ключ в конкретный DC, клиент ставит его
 * постоянным ключом этого DC и работает дальше обычным путём. Никаких
 * одноразовых токенов здесь нет и быть не может: токен создаётся на одном DC,
 * принимается только на нём же и требует второй уже авторизованной сессии — на
 * телефоне её нет, а попытка «подтвердить» токен тем же самым ключом создаёт
 * ровно ту ситуацию с двумя копиями ключа, из-за которой Telegram завершает
 * сессию. Поэтому путь один и он же самый быстрый.
 *
 * <p>Порядок важен: сначала чистим слот (иначе в запрос уйдёт ключ от прошлой
 * неудачной попытки, и сервер ответит AUTH_KEY_UNREGISTERED — «сессия уже
 * недействительна», хотя файл в порядке), потом ставим ключ и домашний DC,
 * и только потом проверяем ключ запросом {@code users.getFullUser}.
 */
public final class PengramSessionLogin {

    /** режим по умолчанию: ни одного вопроса пользователю */
    public static final String MODE_AUTO = "auto";
    /** оставлены для совместимости: оба означают тот же прямой вход */
    public static final String MODE_SAFE = "safe";
    public static final String MODE_INSTANT = "instant";

    /**
     * Без логина (аккаунта ещё нет), с правом неавторизованного запроса и с
     * внятной ошибкой сервера вместо бесконечного ожидания.
     */
    private static final int FLAGS = ConnectionsManager.RequestFlagWithoutLogin
            | ConnectionsManager.RequestFlagFailOnServerErrors
            | ConnectionsManager.RequestFlagEnableUnauthorized;

    public interface Listener {
        void onSuccess(TLGen_auth_Authorization_authorization authorization);

        /**
         * Оставлено для совместимости с экраном входа. При входе по файлу
         * пароль не нужен: он уже пройден в том клиенте, который создал ключ.
         */
        void onPasswordNeeded(org.telegram.tgnet.tl.TL_account.Password password);

        /** код ошибки — текст живёт в строках интерфейса */
        void onError(String code);
    }

    /** состояние одного входа: два параллельных входа не мешают друг другу */
    private static final class Flow {
        final int account;
        final PengramSessionFormats.Account session;
        final Listener listener;
        boolean cancelled;
        /** одна автоматическая повторная попытка на дубликат ключа и сеть */
        boolean retried;

        Flow(int account, PengramSessionFormats.Account session, Listener listener) {
            this.account = account;
            this.session = session;
            this.listener = listener;
        }
    }

    private static Flow active;

    private PengramSessionLogin() {
    }

    /**
     * Идентификатор ключа — младшие 64 бита SHA-1, ровно как в handshake.
     * Считаем здесь, а не в нативе: формулу можно проверить тестом, не поднимая
     * сеть, а ошибка в ней ломает вообще все запросы.
     */
    public static long authKeyId(byte[] authKey) {
        if (authKey == null || authKey.length != 256) {
            return 0;
        }
        try {
            final byte[] sha = MessageDigest.getInstance("SHA-1").digest(authKey);
            long value = 0;
            for (int a = 19; a >= 12; --a) {
                value = (value << 8) | (sha[a] & 0xFF);
            }
            return value;
        } catch (Throwable error) {
            return 0;
        }
    }

    /**
     * Вход по уже разобранной сессии. Режим принимается только для
     * совместимости: любой из них означает прямой вход ключом.
     */
    /** Идёт импорт именно в этот слот — события отзыва чужого ключа игнорируются локальной копией. */
    public static boolean isImporting(int account) {
        final Flow flow = active;
        return flow != null && flow.account == account;
    }

    private static boolean slotHasAuthKeyId(int slot, long keyId) {
        if (keyId == 0) {
            return false;
        }
        final byte[] key = new byte[256];
        try {
            if (ConnectionsManager.getInstance(slot).copyAuthKey(key) == 0) {
                return false;
            }
            return authKeyId(key) == keyId;
        } catch (Throwable e) {
            return false;
        } finally {
            java.util.Arrays.fill(key, (byte) 0);
        }
    }

    public static void start(final int targetAccount, final PengramSessionFormats.Account session,
                             final String mode, final Listener listener) {
        if (session == null || !session.isUsable() || authKeyId(session.authKey) == 0) {
            listener.onError("invalid_key");
            return;
        }
        final long keyId = authKeyId(session.authKey);
        // Один ключ — один слот. Тот же постоянный ключ, уже живущий в другом
        // слоте, импортировать нельзя: сервер отзовёт его у обоих, и живой
        // аккаунт умрёт молча. Пользователь просто переключится на него.
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (a != targetAccount && UserConfig.getInstance(a).getClientUserId() != 0
                    && slotHasAuthKeyId(a, keyId)) {
                listener.onError("key_duplicated");
                return;
            }
        }
        // Слот занят живым аккаунтом: ни в коем случае не сносим его мёртвым
        // файлом. Разрешаем только тот же ключ или тот же аккаунт из файла.
        if (targetAccount >= 0 && targetAccount < UserConfig.MAX_ACCOUNT_COUNT
                && UserConfig.getInstance(targetAccount).isClientActivated()
                && !slotHasAuthKeyId(targetAccount, keyId)) {
            final long slotUserId = UserConfig.getInstance(targetAccount).getClientUserId();
            if (session.userId == 0 || session.userId != slotUserId) {
                listener.onError("no_slot");
                return;
            }
        }
        cancel();
        final Flow flow = new Flow(targetAccount, session, listener);
        active = flow;
        connect(flow);
    }

    /** Отмена: ключ из файла затирается, слот остаётся чистым. */
    public static void cancel() {
        final Flow flow = active;
        active = null;
        if (flow == null) {
            return;
        }
        flow.cancelled = true;
        flow.session.clear();
    }

    /**
     * Прямой вход: ключ становится постоянным ключом своего DC, дальше обычный
     * запрос проверяет, что Telegram этот ключ знает.
     */
    private static void connect(final Flow flow) {
        final ConnectionsManager manager = ConnectionsManager.getInstance(flow.account);
        final PengramSessionFormats.Account session = flow.session;

        // В слоте мог остаться ключ (или userId) от прошлой попытки входа: с ним
        // первый же запрос ушёл бы «чужим» ключом. Чистим до импорта.
        manager.cleanup(true);
        manager.importAuthorization(session.dcId, session.authKey, authKeyId(session.authKey));
        // Если формат сессии знает владельца ключа (Pyrogram/tdata), сразу
        // сообщаем id нативному слою: проверочный запрос тогда идёт
        // авторизованным путём, а не в очереди «без логина», которая на
        // чистом слоте может долго ждать handshake. Это не вход: настоящий
        // вход по-прежнему ставит onAuthSuccess, а при неудаче id сбрасываем.
        if (session.userId > 0) {
            manager.setUserId(session.userId);
        }

        final TLMethod_users_getFullUser request = new TLMethod_users_getFullUser();
        request.id = new TLGen_InputUser_inputUserSelf();
        manager.sendRequest(request, (response, error) -> {
            if (flow.cancelled) {
                return;
            }
            TLGen_User user = null;
            if (response instanceof TLGen_users_UserFull) {
                final TLGen_users_UserFull full = (TLGen_users_UserFull) response;
                if (full.full_user != null && full.full_user.user != null) {
                    user = full.full_user.user;
                } else if (full.users != null && !full.users.isEmpty()) {
                    user = full.users.get(0);
                }
            }
            if (user != null && session.userId > 0 && user.id != session.userId) {
                // Файл называет одного владельца ключа, сервер отвечает
                // другим: пара «ключ + id» не сходится — такой вход не делаем,
                // а ключ из слота убираем, чтобы он не остался наполовину
                // вошедшим. Повтор тут не нужен: сервер ответил уверенно.
                manager.setUserId(0);
                manager.cleanup(true);
                fail(flow, "invalid_key");
                return;
            }
            if (user == null) {
                // Ключ не подошёл — не оставляем его в слоте аккаунта.
                manager.setUserId(0);
                manager.cleanup(true);
                final String code = mapError(error);
                // Повторяем ровно один раз и только то, что может быть
                // случайностью: сеть, дубликат ключа и «ключ не найден» —
                // последнее часто означает, что временный ключ не привязался
                // к постоянному в первом handshake, а не что файл мёртв.
                // Бан и несовпадение формата повтором не лечатся.
                if (!flow.retried && ("key_duplicated".equals(code)
                        || "network_error".equals(code) || "session_revoked".equals(code))) {
                    flow.retried = true;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!flow.cancelled && active == flow) {
                            connect(flow);
                        }
                    }, 1500);
                    return;
                }
                fail(flow, code);
                return;
            }
            manager.setUserId(user.id);
            final TLGen_auth_Authorization_authorization authorization = new TLGen_auth_Authorization_authorization();
            authorization.user = user;
            succeed(flow, authorization);
        }, FLAGS);
    }

    private static void succeed(Flow flow, TLGen_auth_Authorization_authorization authorization) {
        active = null;
        // Свежий живой вход: stale-маркер офлайн-копии слота обязан исчезнуть,
        // сеть — проснуться, иначе новый аккаунт родился бы мёртвым.
        PengramLocalKeep.clearLocalOnly(flow.account, true);
        flow.session.clear();
        flow.listener.onSuccess(authorization);
    }

    private static void fail(Flow flow, String code) {
        if (active == flow) {
            active = null;
        }
        flow.session.clear();
        flow.listener.onError(code);
    }

    /** коды ошибок: тексты — в строках интерфейса, ни один ответ сервера не утекает в лог */
    static String mapError(TLRPC.TL_error error) {
        if (error == null || error.text == null) {
            return "network_error";
        }
        final String text = error.text;
        if (text.contains("AUTH_KEY_UNREGISTERED") || text.contains("SESSION_REVOKED")
                || text.contains("AUTH_KEY_INVALID")) {
            return "session_revoked";
        }
        if (text.contains("AUTH_KEY_DUPLICATED")) {
            return "key_duplicated";
        }
        if (text.contains("USER_DEACTIVATED")) {
            return "account_banned";
        }
        if (text.contains("SESSION_PASSWORD_NEEDED")) {
            return "password_required";
        }
        if (text.contains("FLOOD_WAIT")) {
            return "flood_wait";
        }
        if (text.contains("API_ID_INVALID") || text.contains("API_ID_PUBLISHED_FLOOD")) {
            return "api_rejected";
        }
        if (text.contains("LOGIN_TOKEN") || text.contains("TOKEN_EXPIRED")
                || text.contains("TOKEN_INVALID")) {
            return "token_expired";
        }
        if (text.length() == 0 || text.contains("CONNECTION") || text.contains("TIMEOUT")) {
            return "network_error";
        }
        return "login_failed";
    }
}
