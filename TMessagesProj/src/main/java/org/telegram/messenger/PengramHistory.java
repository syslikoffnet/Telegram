package org.telegram.messenger;
import org.telegram.tlgen.*;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import java.io.ByteArrayOutputStream;

/**
 * «Неубиваемое» локальное хранилище удалённых и отредактированных сообщений.
 * Лежит в отдельной базе в files/ (а не в кэше Telegram), поэтому
 * очистка кэша приложения его не трогает.
 */
public class PengramHistory extends SQLiteOpenHelper {

    public static final int ACTION_DELETED = 0;
    public static final int ACTION_EDITED = 1;
    /** полная история переписки: снимок сообщения при первой записи в кэш */
    public static final int ACTION_SAVED = 2;

    public static final int FILTER_ALL = 0;
    public static final int FILTER_DELETED = 1;
    public static final int FILTER_EDITED = 2;
    public static final int FILTER_SAVED = 3;
    /** Только удалённые и отредактированные записи; никогда не включает полную копию чата. */
    public static final int FILTER_CHANGES = 4;

    private static final String DB_NAME = "pengram_history.db";
    private static final int DB_VERSION = 9;
    private static final String TABLE = "history";
    private static final String TABLE_MARKS = "deleted_marks";
    private static final String TABLE_BURNED = "burned_marks";
    private static final String TABLE_PENDING = "pending_edits";
    private static final java.util.concurrent.ConcurrentHashMap<String, Entry> pendingEdits =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static volatile PengramHistory instance;
    private static volatile boolean storageError;
    public static boolean hasStorageError() { return storageError; }
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.CopyOnWriteArraySet<Runnable> changeListeners =
            new java.util.concurrent.CopyOnWriteArraySet<>();

    public static void addChangeListener(Runnable listener) {
        if (listener != null) changeListeners.add(listener);
    }

    public static void removeChangeListener(Runnable listener) {
        changeListeners.remove(listener);
    }

    private static final java.util.concurrent.atomic.AtomicBoolean changePending = new java.util.concurrent.atomic.AtomicBoolean();
    private static void notifyChanged() {
        if (!changePending.compareAndSet(false, true)) return;
        AndroidUtilities.runOnUIThread(() -> {
            changePending.set(false);
            for (Runnable listener : changeListeners) {
                try { listener.run(); } catch (Throwable e) { FileLog.e(e); }
            }
        }, 16);
    }

    /**
     * Pengram: набор «удалено» поменялся. Открытый чат должен перекрасить
     * видимые сообщения сразу, а не после перезахода. Слушатели те же, что у
     * истории, поэтому отдельной подписки держать не нужно.
     */
    public static void notifyMarksChanged() {
        notifyChanged();
    }

    public static class Entry {
        public long rowId;
        public int account;
        public long dialogId;
        public int messageId;
        public long fromId;
        public int date;       // дата самого сообщения
        public int savedAt;    // когда мы это записали
        public int action;
        public String text;
        public String prevText;
        public boolean out;
        public byte[] data;    // сериализованное TLRPC.Message (может быть null)
        public byte[] prevData; // старая фото/видео-версия, если была доступна локально
        public String prevMediaPath; // постоянная копия старого вложения, если было в кэше
    }

    private PengramHistory(android.content.Context context) {
        super(context, DB_NAME, null, DB_VERSION, db -> {
            storageError = true;
            FileLog.e("Pengram archive corrupt; original database retained for recovery");
            notifyChanged();
        });
        setWriteAheadLoggingEnabled(true);
    }

    public static PengramHistory getInstance() {
        if (instance == null) {
            synchronized (PengramHistory.class) {
                if (instance == null && ApplicationLoader.applicationContext != null) {
                    instance = new PengramHistory(ApplicationLoader.applicationContext);
                }
            }
        }
        return instance;
    }

    private static volatile boolean warmedUp;
    private static final java.util.concurrent.atomic.AtomicBoolean warmUpScheduled = new java.util.concurrent.atomic.AtomicBoolean();

    /**
     * Pengram: база архива открывается и мигрируется в фоне на старте приложения.
     * Иначе первый доступ (merge призраков при входе в чат, экран удалёнок)
     * платил полную цену открытия/миграций на главном потоке — вход в чат
     * выглядел бесконечной загрузкой, а экран удалёнок висел на «Loading».
     */
    public static void warmUp() {
        if (warmedUp || !warmUpScheduled.compareAndSet(false, true)) {
            return;
        }
        executor.execute(() -> {
            try {
                final PengramHistory history = getInstance();
                if (history != null) {
                    history.getReadableDatabase();
                    warmedUp = true;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                warmUpScheduled.set(false);
            }
        });
    }

    public static boolean isWarmedUp() {
        return warmedUp;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "account INTEGER NOT NULL DEFAULT 0," +
                "dialog_id INTEGER NOT NULL," +
                "message_id INTEGER NOT NULL," +
                "from_id INTEGER NOT NULL DEFAULT 0," +
                "date INTEGER NOT NULL DEFAULT 0," +
                "saved_at INTEGER NOT NULL DEFAULT 0," +
                "action INTEGER NOT NULL DEFAULT 0," +
                "text TEXT," +
                "prev_text TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dialog ON " + TABLE + " (dialog_id)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_saved ON " + TABLE + " (saved_at)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_message ON " + TABLE + " (dialog_id, message_id)");
        createV2(db);
        createV3(db);
        createV5(db);
        createV6(db);
        createV7(db);
        createV8(db);
        createV9(db);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.execSQL("PRAGMA synchronous = NORMAL");
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        // Pengram: открытие базы — как в стоке, без работы. Здесь раньше жил
        // PRAGMA quick_check по ВСЕЙ базе (сотни мегабайт с блобами): первый же
        // доступ к нашей базе со storage-потока при правке сообщения мог
        // повесить загрузку чатов на минуты. Реальное повреждение базы и так
        // ловит SQLiteOpenHelper при настоящем открытии.
    }

    /** Аддитивные индексы: открытие базы и миграция происходят на history executor. */
    private void createV8(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_account_dialog ON history (account, dialog_id)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_account_saved ON history (account, saved_at)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_account_action_date ON history (account, action, date)");
    }

    /** v9: метки «сожжено» для одноразового медиа (серверная копия мертва, жива приватная). */
    private void createV9(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_BURNED + " (" +
                "account INTEGER NOT NULL DEFAULT 0," +
                "dialog_id INTEGER NOT NULL," +
                "message_id INTEGER NOT NULL," +
                "date INTEGER NOT NULL DEFAULT 0," +
                "PRIMARY KEY (account, dialog_id, message_id))");
    }

    private void createV7(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_PENDING + " (" +
                "account INTEGER NOT NULL, dialog_id INTEGER NOT NULL, message_id INTEGER NOT NULL," +
                "created_at INTEGER NOT NULL, data BLOB NOT NULL, attach_path TEXT," +
                "PRIMARY KEY (account, dialog_id, message_id))");
    }

    private void createV6(SQLiteDatabase db) {
        try {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN prev_data BLOB");
        } catch (Throwable ignore) {}
        try {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN prev_media_path TEXT");
        } catch (Throwable ignore) {}
    }

    /** Legacy peer_meta had no account column; keep it untouched, never misattribute its rows. */
    private void createV5(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS peer_meta_account (" +
                "account INTEGER NOT NULL," +
                "peer_id INTEGER NOT NULL," +
                "last_online INTEGER NOT NULL DEFAULT 0," +
                "read_date INTEGER NOT NULL DEFAULT 0," +
                "PRIMARY KEY (account, peer_id))");
    }

    private void createV3(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_MARKS + " (" +
                "account INTEGER NOT NULL DEFAULT 0," +
                "dialog_id INTEGER NOT NULL," +
                "message_id INTEGER NOT NULL," +
                "date INTEGER NOT NULL DEFAULT 0," +
                "PRIMARY KEY (account, dialog_id, message_id))");
        try {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN data BLOB");
        } catch (Throwable ignore) {}
        try {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN out INTEGER NOT NULL DEFAULT 0");
        } catch (Throwable ignore) {}
    }

    private void createV2(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS peer_meta (" +
                "peer_id INTEGER PRIMARY KEY," +
                "last_online INTEGER NOT NULL DEFAULT 0," +
                "read_date INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS saved_media (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "uri TEXT," +
                "path TEXT," +
                "size INTEGER NOT NULL DEFAULT 0," +
                "saved_at INTEGER NOT NULL DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createV2(db);
        }
        if (oldVersion < 3) {
            createV3(db);
        }
        if (oldVersion < 5) {
            createV5(db);
        }
        if (oldVersion < 6) {
            createV6(db);
        }
        if (oldVersion < 7) {
            createV7(db);
        }
        if (oldVersion < 8) {
            createV8(db);
        }
        if (oldVersion < 9) {
            createV9(db);
        }
        if (oldVersion < 4) {
            // старые записи лежат несжатыми — ужмём их в фоне и вернём место файлу
            pendingCompaction = true;
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_message ON " + TABLE + " (dialog_id, message_id)");
            } catch (Throwable ignore) {}
        }
    }

    // ------------------------------------------------------------------ запись

    private static String pendingKey(int account, long dialogId, int messageId) {
        return account + ":" + dialogId + ":" + messageId;
    }

    /** Capture our own edit BEFORE Telegram optimistically overwrites the local row. */
    public static void rememberPendingEdit(int account, TLRPC.Message message) {
        // Вызывается со стоковых потоков (SendMessagesHelper): сбой Pengram не
        // должен ломать штатную отправку/правку.
        try {
        if (message == null || (!isArchivableSnapshot(MessageObject.getDialogId(message), message, ACTION_EDITED)
                && !isRetainableEphemeral(MessageObject.getDialogId(message), message))) return;
        final byte[] snapshot = serialize(message);
        final PengramHistory history = getInstance();
        if (snapshot == null || history == null) return;
        final long dialogId = MessageObject.getDialogId(message);
        final int messageId = message.id;
        final Entry pending = new Entry();
        pending.data = snapshot;
        pending.prevMediaPath = message.attachPath;
        pending.savedAt = (int) (System.currentTimeMillis() / 1000L);
        pendingEdits.put(pendingKey(account, dialogId, messageId), pending);
        executor.execute(() -> {
            try {
                ContentValues cv = new ContentValues();
                cv.put("account", account);
                cv.put("dialog_id", dialogId);
                cv.put("message_id", messageId);
                cv.put("created_at", pending.savedAt);
                cv.put("data", pack(snapshot));
                cv.put("attach_path", pending.prevMediaPath);
                history.getWritableDatabase().insertWithOnConflict(TABLE_PENDING, null, cv,
                        SQLiteDatabase.CONFLICT_REPLACE);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Available on the storage queue, even after a process restart during an edit. */
    public static TLRPC.Message pendingEditSnapshot(int account, long dialogId, int messageId) {
        final String key = pendingKey(account, dialogId, messageId);
        Entry pending = pendingEdits.get(key);
        if (pending == null) {
            final PengramHistory history = getInstance();
            if (history == null) return null;
            Cursor c = null;
            try {
                c = history.getReadableDatabase().rawQuery(
                        "SELECT created_at, data, attach_path FROM " + TABLE_PENDING
                                + " WHERE account = ? AND dialog_id = ? AND message_id = ?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(messageId)});
                if (c.moveToFirst()) {
                    pending = new Entry();
                    pending.savedAt = c.getInt(0);
                    pending.data = c.getBlob(1);
                    pending.prevMediaPath = c.getString(2);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (c != null) c.close();
            }
        }
        // An abandoned/failed edit must not be mistaken for a much later edit.
        if (pending == null || System.currentTimeMillis() / 1000L - pending.savedAt > 86400) return null;
        TLRPC.Message result = deserialize(pending.data, account);
        if (result != null) result.attachPath = pending.prevMediaPath;
        return result;
    }

    public static void clearPendingEdit(int account, long dialogId, int messageId) {
        try {
        pendingEdits.remove(pendingKey(account, dialogId, messageId));
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                history.getWritableDatabase().delete(TABLE_PENDING,
                        "account = ? AND dialog_id = ? AND message_id = ?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(messageId)});
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * Pengram: сохранение предыдущей версии правки. Полностью на history
     * executor (см. MessagesController.pengramSaveEdited): pending-снапшот и
     * запись в нашу базу не должны выполняться на storage-потоке Telegram —
     * ни блокировать его нашей базой, ни умирать его смертью.
     */
    public static void saveEditedVersion(final int account, final long dialogId, final int messageId,
                                         final long fromId, final int date, final boolean out,
                                         final String newText, final byte[] data,
                                         final TLRPC.Message telegramSnapshot) {
        executor.execute(() -> {
            try {
                // Own edits optimistically replace the storage row before the server
                // confirms them. Prefer the durable pre-edit snapshot in that case.
                TLRPC.Message previous = pendingEditSnapshot(account, dialogId, messageId);
                if (previous == null) {
                    previous = telegramSnapshot;
                }
                if (previous == null) {
                    // Do not publish an edited-version record/mark when Telegram has
                    // already replaced the row and no durable before-image survived.
                    clearPendingEdit(account, dialogId, messageId);
                    return;
                }
                String oldText = describe(previous);
                if (oldText == null) {
                    oldText = getLastKnownText(account, dialogId, messageId);
                }
                final TLRPC.Message current = deserialize(data, account);
                final boolean changedMedia = current != null && isEditedPhotoOrVideo(previous, current);
                // Formatting-only and caption/media edits can leave the summary
                // unchanged. Save the full revision; the archive deduplicates exact
                // server updates instead of discarding meaningful same-text edits.
                save(account, dialogId, messageId, fromId, date,
                        ACTION_EDITED, newText, oldText, out, data, previous,
                        changedMedia && PengramConfig.isSavingEditedMedia(account));
                // The history executor saves first and deletes the pending copy second.
                clearPendingEdit(account, dialogId, messageId);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public static void save(final int account, final long dialogId, final int messageId, final long fromId,
                            final int date, final int action, final String text, final String prevText) {
        save(account, dialogId, messageId, fromId, date, action, text, prevText, false, null);
    }

    public static void save(final int account, final long dialogId, final int messageId, final long fromId,
                            final int date, final int action, final String text, final String prevText,
                            final boolean out, final byte[] data) {
        save(account, dialogId, messageId, fromId, date, action, text, prevText, out, data, null);
    }

    public static void save(final int account, final long dialogId, final int messageId, final long fromId,
                            final int date, final int action, final String text, final String prevText,
                            final boolean out, final byte[] data, final TLRPC.Message previous) {
        save(account, dialogId, messageId, fromId, date, action, text, prevText, out, data, previous, false);
    }

    public static void save(final int account, final long dialogId, final int messageId, final long fromId,
                            final int date, final int action, final String text, final String prevText,
                            final boolean out, final byte[] data, final TLRPC.Message previous,
                            final boolean keepMedia) {
        try {
            PengramSenderHydrator.rememberPeer(account, fromId != 0 ? fromId : dialogId);
            enqueueSave(account, dialogId, messageId, fromId, date, action, text, prevText, out, data, previous, keepMedia);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void enqueueSave(final int account, final long dialogId, final int messageId, final long fromId,
                            final int date, final int action, final String text, final String prevText,
                            final boolean out, final byte[] data, final TLRPC.Message previous, final boolean keepMedia) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0 || messageId <= 0 || DialogObject.isEncryptedDialog(dialogId)
                || isUserDeleted(account, dialogId, messageId)) return;
        // A deletion marker must point to a durable serialized before-image; a
        // description-only placeholder is not an archived message snapshot.
        if (action == ACTION_DELETED && data == null) return;
        if (TextUtils.isEmpty(text) && TextUtils.isEmpty(prevText) && data == null && previous == null) {
            return;
        }
        final PengramHistory history = getInstance();
        if (history == null) {
            return;
        }
        enqueueSaveTask(account, dialogId, messageId, fromId, date, action, text, prevText, out, data, previous, keepMedia, history, true);
    }

    private static void enqueueSaveTask(final int account, final long dialogId, final int messageId, final long fromId,
                                        final int date, final int action, final String text, final String prevText,
                                        final boolean out, final byte[] data, final TLRPC.Message previous,
                                        final boolean keepMedia, final PengramHistory history, final boolean allowRetry) {
        executor.execute(() -> {
            try {
                if (isUserDeleted(account, dialogId, messageId)) return;
                // Удаление одного и того же сообщения прилетает не один раз: из апдейта,
                // из локальной чистки, из перезагрузки диалога. Вторая копия ничего не
                // добавляет, а место занимает — поэтому для удалённых пишем один раз.
                if (action == ACTION_DELETED && messageId != 0 && hasDeletedSnapshot(account, dialogId, messageId)) {
                    markDeleted(account, dialogId, java.util.Collections.singletonList(messageId));
                    return;
                }
                if (action == ACTION_EDITED && messageId != 0
                        && isSameLastEdit(account, dialogId, messageId, text, data)) {
                    return; // duplicate update from the server or optimistic send
                }
                ContentValues cv = new ContentValues();
                cv.put("account", account);
                cv.put("dialog_id", dialogId);
                cv.put("message_id", messageId);
                cv.put("from_id", fromId);
                cv.put("date", date);
                cv.put("saved_at", (int) (System.currentTimeMillis() / 1000L));
                cv.put("action", action);
                cv.put("text", text);
                cv.put("prev_text", prevText);
                cv.put("out", out ? 1 : 0);
                if (data != null) {
                    cv.put("data", pack(data));
                }
                if (previous != null) {
                    // Copy the cached old attachment on the history executor, never while
                    // holding Telegram's storage queue. No server-side media is downloaded.
                    if (keepMedia) {
                        String savedPath = preserveEditedMedia(account, dialogId, previous);
                        if (savedPath != null) cv.put("prev_media_path", savedPath);
                    }
                    byte[] oldData = serialize(previous);
                    if (oldData != null) cv.put("prev_data", pack(oldData));
                }
                final SQLiteDatabase db = history.getWritableDatabase();
                db.beginTransaction();
                try {
                    if (db.insertOrThrow(TABLE, null, cv) < 0) throw new IllegalStateException("History insert failed");
                    if (action == ACTION_DELETED) insertDeletedMark(db, account, dialogId, messageId);
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
                // Только после COMMIT: при ENOSPC/rollback ложной метки не появится.
                if (action == ACTION_DELETED) publishDeletedMark(account, dialogId, messageId);
                maybeEnforceLimits();
                invalidateCounts(dialogId);
                notifyChanged();
            } catch (Throwable e) {
                FileLog.e(e);
                // Снимок удалённого не доехал (DB busy/ошибка записи): один
                // отложенный повтор. Без него удержанная storage-ом строка
                // остаётся без снимка и метки и после перезахода выглядит
                // обычным сообщением — молчаливая потеря недопустима.
                if (allowRetry && action == ACTION_DELETED) {
                    AndroidUtilities.runOnUIThread(() -> enqueueSaveTask(account, dialogId, messageId, fromId, date, action, text, prevText, out, data, previous, keepMedia, history, false), 400L);
                }
            }
        });
    }

    /**
     * Pengram: полная история переписки в собственной базе (не в кэше Telegram).
     * Дублирует сообщения, которые попадают в локальный кэш: загрузки истории,
     * апдейты, отправленные. Вставка одним транзакционным батчем с одним
     * notify — большая подгрузка не дёргает счётчики и списки по сто раз.
     *
     * @ force true — снимок обязателен независимо от настройки (бан/кик: копия чата
     *               в момент, когда сервер перестаёт отдавать историю).
     */
    public static void saveSavedBatch(final int account, final ArrayList<TLRPC.Message> messages, final boolean force) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || messages == null || messages.isEmpty()) return;
        if (!force && !PengramConfig.isSavingMessages(account)) return;
        final PengramHistory history = getInstance();
        if (history == null) return;
        final ArrayList<TLRPC.Message> batch = new ArrayList<>(messages);
        executor.execute(() -> {
            try {
                boolean any = false;
                final SQLiteDatabase db = history.getWritableDatabase();
                db.beginTransaction();
                try {
                    for (int i = 0, size = batch.size(); i < size; i++) {
                        final TLRPC.Message message = batch.get(i);
                        if (message == null) continue;
                        final long dialogId = MessageObject.getDialogId(message);
                        if (isUserDeleted(account, dialogId, message.id)) continue;
                        // Секрет- и саморазрушающиеся сообщения не покидают свой кэш;
                        // свои/чужие и боты здесь без разбору — это история чата целиком.
                        if (dialogId == 0 || !isArchivableSnapshot(dialogId, message, ACTION_SAVED)) continue;
                        if (hasEntry(account, dialogId, message.id, ACTION_SAVED)) continue;
                        final long fromId = message.from_id != null
                                ? DialogObject.getPeerDialogId(message.from_id) : dialogId;
                        final ContentValues cv = new ContentValues();
                        cv.put("account", account);
                        cv.put("dialog_id", dialogId);
                        cv.put("message_id", message.id);
                        cv.put("from_id", fromId);
                        cv.put("date", message.date);
                        cv.put("saved_at", (int) (System.currentTimeMillis() / 1000L));
                        cv.put("action", ACTION_SAVED);
                        cv.put("text", describe(message));
                        cv.put("out", message.out ? 1 : 0);
                        final byte[] data = serialize(message);
                        if (data != null) {
                            cv.put("data", pack(data));
                        }
                        if (db.insertOrThrow(TABLE, null, cv) < 0) {
                            throw new IllegalStateException("History insert failed");
                        }
                        any = true;
                    }
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
                if (any) {
                    maybeEnforceLimits();
                    invalidateCounts(0);
                    notifyChanged();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static boolean isSameLastEdit(int account, long dialogId, int messageId,
                                          String text, byte[] data) {
        final PengramHistory history = getInstance();
        if (history == null) return false;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT text, data FROM " + TABLE
                            + " WHERE account = ? AND dialog_id = ? AND message_id = ? AND action = ?"
                            + " ORDER BY id DESC LIMIT 1",
                    new String[]{String.valueOf(account), String.valueOf(dialogId),
                            String.valueOf(messageId), String.valueOf(ACTION_EDITED)});
            if (!c.moveToFirst()) return false;
            if (data != null) {
                byte[] previous = c.getBlob(1);
                return previous != null && java.util.Arrays.equals(unpack(previous), data);
            }
            return c.isNull(1) && TextUtils.equals(c.getString(0), text);
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            if (c != null) c.close();
        }
    }

    /** есть ли уже запись об удалении этого сообщения */
    private static boolean hasEntry(int account, long dialogId, int messageId) {
        return hasEntry(account, dialogId, messageId, ACTION_DELETED);
    }

    /** есть ли уже запись этого типа о сообщении (дедуп полной истории и правок) */
    private static boolean hasEntry(int account, long dialogId, int messageId, int action) {
        final PengramHistory history = getInstance();
        if (history == null) {
            return false;
        }
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT 1 FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND message_id = ? AND action = ? LIMIT 1",
                    new String[]{String.valueOf(account), String.valueOf(dialogId),
                            String.valueOf(messageId), String.valueOf(action)});
            return c.moveToFirst();
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignore) {}
            }
        }
    }

    /** An edited/deleted marker may only be backed by a recoverable serialized before-image. */
    private static boolean hasDeletedSnapshot(int account, long dialogId, int messageId) {
        final PengramHistory history = getInstance();
        if (history == null) return false;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT 1 FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND message_id = ? AND action = ? AND data IS NOT NULL LIMIT 1",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(messageId), String.valueOf(ACTION_DELETED)});
            return c.moveToFirst();
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
    }

    /** сериализует сообщение целиком — чтобы потом показать его как настоящее */
    public static byte[] serialize(TLRPC.Message message) {
        if (message == null) {
            return null;
        }
        try {
            final int attachLen = message.attachPath == null ? 0 : message.attachPath.length() * 3;
            final org.telegram.tgnet.NativeByteBuffer buffer = new org.telegram.tgnet.NativeByteBuffer(message.getObjectSize() + attachLen + 64);
            message.serializeToStream(buffer);
            // Pengram: свой хвост с attachPath. Штатный readAttachPath для входящих
            // сообщений путь не читает вообще — без хвоста снапшот терял файл.
            buffer.writeString(message.attachPath == null ? "" : message.attachPath);
            final int writtenLength = buffer.position();
            final byte[] bytes = new byte[writtenLength];
            buffer.position(0);
            buffer.readBytes(bytes, false);
            buffer.reuse();
            return bytes;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static TLRPC.Message deserialize(byte[] stored) {
        return deserialize(stored, UserConfig.selectedAccount);
    }

    /** Deserialise against the specified account, even if the user switches accounts mid-export. */
    public static TLRPC.Message deserialize(byte[] stored, int account) {
        try {
            return deserializeUnpacked(unpack(stored), account);
        } catch (CorruptSnapshotException e) {
            return null;
        }
    }

    /** Битый снимок: чтение вышло за конец буфера. Штатный NativeByteBuffer с
     *  exception=false на ошибке возвращает 0/"" и СБРАСЫВАЕТ позицию назад —
     *  любой цикл поверх таких чтений крутится вечно на одном месте. */
    private static final class CorruptSnapshotException extends RuntimeException {
        CorruptSnapshotException(String message) {
            super(message);
        }
        CorruptSnapshotException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Строгий буфер для снапшотов: любое чтение за границей — CorruptSnapshotException. */
    private static final class GuardedNativeByteBuffer extends org.telegram.tgnet.NativeByteBuffer {
        GuardedNativeByteBuffer(int size) throws Exception {
            super(size);
        }

        private void requireRemaining(int count) {
            if (count < 0 || remaining() < count) {
                throw new CorruptSnapshotException("read past end: need " + count + " have " + remaining());
            }
        }

        @Override
        public byte readByte(boolean exception) {
            requireRemaining(1);
            return super.readByte(true);
        }

        @Override
        public int readInt32(boolean exception) {
            requireRemaining(4);
            return super.readInt32(true);
        }

        @Override
        public long readInt64(boolean exception) {
            requireRemaining(8);
            return super.readInt64(true);
        }

        @Override
        public float readFloat(boolean exception) {
            requireRemaining(4);
            return super.readFloat(true);
        }

        @Override
        public boolean readBool(boolean exception) {
            final int constructor = readInt32(true);
            if (constructor == 0x997275b5) {
                return true;
            } else if (constructor == 0xbc799737) {
                return false;
            }
            throw new CorruptSnapshotException("not a bool: " + constructor);
        }

        @Override
        public double readDouble(boolean exception) {
            requireRemaining(8);
            return super.readDouble(true);
        }

        @Override
        public void readBytes(byte[] b, boolean exception) {
            requireRemaining(b.length);
            super.readBytes(b, true);
        }

        @Override
        public void readBytes(byte[] b, int offset, int count, boolean exception) {
            requireRemaining(count);
            super.readBytes(b, offset, count, true);
        }

        @Override
        public byte[] readData(int count, boolean exception) {
            requireRemaining(count);
            return super.readData(count, true);
        }

        @Override
        public String readString(boolean exception) {
            return new String(readStringBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        @Override
        public byte[] readByteArray(boolean exception) {
            return readStringBytes();
        }

        @Override
        public org.telegram.tgnet.NativeByteBuffer readByteBuffer(boolean exception) {
            final byte[] bytes = readStringBytes();
            try {
                final org.telegram.tgnet.NativeByteBuffer b = new org.telegram.tgnet.NativeByteBuffer(bytes.length);
                if (bytes.length > 0) {
                    b.writeBytes(bytes);
                }
                b.position(0);
                return b;
            } catch (Exception e) {
                throw new CorruptSnapshotException("bytebuffer", e);
            }
        }

        @Override
        public void skip(int count) {
            requireRemaining(count);
            position(getPosition() + count);
        }

        private byte[] readStringBytes() {
            requireRemaining(1);
            int sl = 1;
            int l = super.readByte(true) & 0xff;
            if (l >= 254) {
                requireRemaining(3);
                l = (super.readByte(true) & 0xff)
                        | ((super.readByte(true) & 0xff) << 8)
                        | ((super.readByte(true) & 0xff) << 16);
                sl = 4;
            }
            if (l < 0 || l > remaining()) {
                throw new CorruptSnapshotException("string size " + l + " remaining " + remaining());
            }
            final byte[] b = new byte[l];
            if (l > 0) {
                super.readBytes(b, true);
            }
            final int pad = (4 - ((l + sl) % 4)) % 4;
            if (pad > 0) {
                requireRemaining(pad);
                for (int i = 0; i < pad; i++) {
                    super.readByte(true);
                }
            }
            return b;
        }
    }

    /** Снимки, признанные битыми в этом процессе: повторный разбор не нужен. */
    private static final java.util.Set<String> badSnapshots =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** Битый blob не воскрешаем повторно: обнуляем data (текстовая строка для
     *  экрана удалёнок остаётся), чтобы вход в чат больше на нём не зависал. */
    private static void quarantineCorruptSnapshot(int account, long dialogId, int messageId, int length) {
        try {
            if (!badSnapshots.add(pendingKey(account, dialogId, messageId))) {
                return;
            }
        } catch (Throwable ignore) {
            return;
        }
        try {
            PengramCrashReport.logEvent("битый снимок сообщения " + messageId + " в диалоге " + dialogId + " изолирован и больше не читается");
        } catch (Throwable ignore) {
        }
        executor.execute(() -> {
            try {
                final PengramHistory history = getInstance();
                if (history != null) {
                    history.getWritableDatabase().execSQL(
                            "UPDATE " + TABLE + " SET data = NULL WHERE account = ? AND dialog_id = ? AND message_id = ?",
                            new Object[]{account, dialogId, messageId});
                }
            } catch (Throwable ignore) {
            }
        });
    }

    private static TLRPC.Message deserializeUnpacked(byte[] data, int account) {
        if (data == null || data.length == 0) {
            return null;
        }
        org.telegram.tgnet.NativeByteBuffer buffer = null;
        try {
            buffer = new GuardedNativeByteBuffer(data.length);
            buffer.writeBytes(data);
            buffer.position(0);
            TLRPC.Message message = TLRPC.Message.TLdeserialize(buffer, buffer.readInt32(false), false);
            if (message != null) {
                message.readAttachPath(buffer, UserConfig.getInstance(account).clientUserId);
                // Pengram-хвост: последний абсолютный путь — сохранённый attachPath
                // (штатный для входящих не читается, см. serialize). Старые снапшоты
                // без хвоста дают только штатную строку — она тоже может быть
                // настоящим путём файла, хуже от неё не станет.
                try {
                    String savedAttach = null;
                    int pengramTailPos = -1;
                    while (buffer.remaining() > 0) {
                        final int pengramPos = buffer.getPosition();
                        if (pengramPos == pengramTailPos) {
                            break;
                        }
                        pengramTailPos = pengramPos;
                        final String candidate = buffer.readString(false);
                        if (candidate != null && candidate.startsWith("/")) {
                            savedAttach = candidate;
                        }
                    }
                    if (savedAttach != null) {
                        message.attachPath = savedAttach;
                    }
                } catch (Throwable ignore) {}
            }
            return message;
        } catch (CorruptSnapshotException e) {
            throw e;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (buffer != null) {
                try { buffer.reuse(); } catch (Throwable ignore) {}
            }
        }
    }

    // ------------------------------------------------- кэш распакованных снимков
    // Merge призраков и экран удалёнок декодируют одни и те же снимки при
    // каждой загрузке/показе: распаковка (Inflater) — главный расход.
    // Ключ включает длину и хэш сжатого blob: перезаписанный снимок даёт
    // другой ключ и не может отдать старую распаковку.
    private static final int SNAPSHOT_CACHE_MAX_BYTES = 16 * 1024 * 1024;
    private static final java.util.LinkedHashMap<String, byte[]> snapshotBytesCache =
            new java.util.LinkedHashMap<>(64, 0.75f, true);
    private static int snapshotBytesCacheSize;

    /** Как {@link #deserialize(byte[], int)}, но с кэшем распакованных байт по (account,dialog,message). */
    public static TLRPC.Message deserializeSnapshot(int account, long dialogId, int messageId, byte[] stored) {
        if (stored == null || stored.length == 0) {
            return null;
        }
        if (badSnapshots.contains(pendingKey(account, dialogId, messageId))) {
            return null;
        }
        final String key = account + ":" + dialogId + ":" + messageId + ":" + stored.length + ":" + java.util.Arrays.hashCode(stored);
        byte[] data;
        synchronized (snapshotBytesCache) {
            data = snapshotBytesCache.get(key);
        }
        if (data == null) {
            data = unpack(stored);
            if (data != null && data.length > 0 && data.length <= SNAPSHOT_CACHE_MAX_BYTES) {
                synchronized (snapshotBytesCache) {
                    final byte[] prev = snapshotBytesCache.put(key, data);
                    snapshotBytesCacheSize += data.length - (prev != null ? prev.length : 0);
                    while (snapshotBytesCacheSize > SNAPSHOT_CACHE_MAX_BYTES && !snapshotBytesCache.isEmpty()) {
                        final java.util.Map.Entry<String, byte[]> eldest = snapshotBytesCache.entrySet().iterator().next();
                        snapshotBytesCache.remove(eldest.getKey());
                        snapshotBytesCacheSize -= eldest.getValue().length;
                    }
                }
            }
        }
        try {
            return deserializeUnpacked(data, account);
        } catch (CorruptSnapshotException e) {
            synchronized (snapshotBytesCache) {
                final byte[] removed = snapshotBytesCache.remove(key);
                if (removed != null) {
                    snapshotBytesCacheSize -= removed.length;
                }
            }
            quarantineCorruptSnapshot(account, dialogId, messageId, stored.length);
            return null;
        }
    }

    // ------------------------------------------------- сжатие записей

    /**
     * Метка сжатой записи.
     *
     * Сериализованное сообщение начинается с номера TL-конструктора, и ни один
     * из них не начинается с этих четырёх байт — значит, по первым байтам всегда
     * понятно, сжата запись или досталась от старой версии. Поэтому старые
     * записи продолжают читаться как есть, без миграции «всё или ничего».
     */
    private static final byte[] PACK_MAGIC = {'P', 'G', 'Z', '1'};

    /** blob сообщения ужимается раза в два-три: это текст, имена и TL-поля */
    static byte[] pack(byte[] raw) {
        if (raw == null || raw.length < 64) {
            return raw;   // мелочь сжимать невыгодно: заголовок съест выигрыш
        }
        Deflater deflater = null;
        try {
            deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
            deflater.setInput(raw);
            deflater.finish();
            final ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 2);
            out.write(PACK_MAGIC, 0, PACK_MAGIC.length);
            final byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                final int written = deflater.deflate(buffer);
                if (written <= 0) {
                    break;
                }
                out.write(buffer, 0, written);
            }
            final byte[] packed = out.toByteArray();
            // если сжатие не помогло (уже сжатое видео в превью и т.п.) — храним как есть
            return packed.length < raw.length ? packed : raw;
        } catch (Throwable e) {
            FileLog.e(e);
            return raw;
        } finally {
            if (deflater != null) {
                try { deflater.end(); } catch (Throwable ignore) {}
            }
        }
    }

    static boolean isPacked(byte[] data) {
        if (data == null || data.length <= PACK_MAGIC.length) {
            return false;
        }
        for (int a = 0; a < PACK_MAGIC.length; a++) {
            if (data[a] != PACK_MAGIC[a]) {
                return false;
            }
        }
        return true;
    }

    static byte[] unpack(byte[] data) {
        if (!isPacked(data)) {
            return data;
        }
        Inflater inflater = null;
        try {
            inflater = new Inflater(true);
            inflater.setInput(data, PACK_MAGIC.length, data.length - PACK_MAGIC.length);
            final ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(65536, data.length));
            final byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                final int read = inflater.inflate(buffer);
                if (read <= 0 || out.size() > 32 * 1024 * 1024 - read) {
                    return null; // Оборванный поток или zip-bomb не превращаем в частичный TL-снимок.
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (inflater != null) {
                try { inflater.end(); } catch (Throwable ignore) {}
            }
        }
    }

    // ------------------------------------------------- метки «сообщение удалено»

    /** Account + dialog: IDs may coincide across logged-in accounts. */
    private static final android.util.SparseArray<android.util.LongSparseArray<java.util.Set<Integer>>> marksCache = new android.util.SparseArray<>();
    /** Lock-free read mirror so 120Hz chat cell binds never contend on marksCache's monitor or allocate String keys. */
    private static final java.util.concurrent.ConcurrentHashMap<Long, java.util.Set<Integer>> fastMarksByDialog =
            new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * Какие диалоги мы уже прочитали из базы. Отдельно от marksCache: кэш может
     * быть заполнен «на лету» (пришло удаление), и тогда раннее «ключ есть —
     * значит всё загружено» навсегда скрывало старые метки этого диалога.
     */
    private static final java.util.Set<Long> marksLoadedDialogs =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
    private static final java.util.Set<Long> marksLoadingDialogs =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
    private static final java.util.concurrent.ConcurrentHashMap<Long, Integer> marksLoadFailures =
            new java.util.concurrent.ConcurrentHashMap<>();
    /** после исчерпания попыток загрузки — тишина по диалогу, иначе кики
     *  слушателя на каждое сохранение долбят БД вечно */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> marksLoadCooldownUntil =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong marksCacheGeneration =
            new java.util.concurrent.atomic.AtomicLong();

    // ------------------------------------------ метки «сожжено» (одноразовое медиа)
    // Серверная копия уничтожена (кнопка «Сжечь» или просмотр), а приватная копия
    // жива и сообщение продолжает показываться. Снимок в архиве не требуется:
    // сообщение не удалено собеседником — оно просто сгорело там.
    private static final android.util.SparseArray<android.util.LongSparseArray<java.util.Set<Integer>>> burnedCache = new android.util.SparseArray<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, java.util.Set<Integer>> fastBurnedByDialog =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Long> burnedLoadedDialogs =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
    private static final java.util.Set<Long> burnedLoadingDialogs =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
    private static final java.util.concurrent.ConcurrentHashMap<Long, Integer> burnedLoadFailures =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> burnedLoadCooldownUntil =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static Long marksKey(int account, long dialogId) {
        final long encodedDid = dialogId < 0 ? ((-dialogId) | (1L << 55)) : (dialogId & ((1L << 55) - 1L));
        return (((long) (account & 0x7F)) << 56) | encodedDid;
    }

    /** minSdk 23: без Collection.removeIf — обычный итератор */
    private static void forgetLoadedMarks(int account) {
        final long accTag = (account & 0x7FL);
        java.util.Iterator<Long> it = marksLoadedDialogs.iterator();
        while (it.hasNext()) {
            final Long k = it.next();
            if (k != null && ((k >>> 56) & 0x7FL) == accTag) {
                it.remove();
            }
        }
        java.util.Iterator<Long> fastIt = fastMarksByDialog.keySet().iterator();
        while (fastIt.hasNext()) {
            final Long k = fastIt.next();
            if (k != null && ((k >>> 56) & 0x7FL) == accTag) {
                fastIt.remove();
            }
        }
    }

    private static java.util.Set<Integer> newConcurrentMarkSet() {
        return java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Integer, Boolean>());
    }

    /** Called while holding marksCache's monitor; avoids allocating keys on every chat row. */
    private static android.util.LongSparseArray<java.util.Set<Integer>> accountMarks(int account) {
        android.util.LongSparseArray<java.util.Set<Integer>> marks = marksCache.get(account);
        if (marks == null) {
            marks = new android.util.LongSparseArray<>();
            marksCache.put(account, marks);
        }
        return marks;
    }

    /** minSdk 23: без Collection.removeIf — обычный итератор */
    private static void forgetLoadedBurned(int account) {
        final long accTag = (account & 0x7FL);
        java.util.Iterator<Long> it = burnedLoadedDialogs.iterator();
        while (it.hasNext()) {
            final Long k = it.next();
            if (k != null && ((k >>> 56) & 0x7FL) == accTag) {
                it.remove();
            }
        }
        java.util.Iterator<Long> fastIt = fastBurnedByDialog.keySet().iterator();
        while (fastIt.hasNext()) {
            final Long k = fastIt.next();
            if (k != null && ((k >>> 56) & 0x7FL) == accTag) {
                fastIt.remove();
            }
        }
    }

    /** Called while holding burnedCache's monitor. */
    private static android.util.LongSparseArray<java.util.Set<Integer>> accountBurnedMarks(int account) {
        android.util.LongSparseArray<java.util.Set<Integer>> marks = burnedCache.get(account);
        if (marks == null) {
            marks = new android.util.LongSparseArray<>();
            burnedCache.put(account, marks);
        }
        return marks;
    }

    // ------------------------------------------------------- счётчики без фризов
    // COUNT(*) по базе занимает десятки миллисекунд, а зовут его из onBindViewHolder
    // и при открытии меню. Поэтому наружу отдаём кэш, а базу опрашиваем в фоне.

    private static final java.util.concurrent.ConcurrentHashMap<String, Integer> countCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> countDirty = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private static final java.util.Set<String> countLoading = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private static String countKey(int account, long dialogId) {
        return countKey(account, dialogId, false);
    }

    private static String countKey(int account, long dialogId, boolean changesOnly) {
        return account + ":" + dialogId + (changesOnly ? ":c" : "");
    }

    /** Count for an account and dialog; account -1 and dialog 0 mean the whole archive. */
    public static int getCountCached(final int account, final long dialogId, final Runnable onUpdated) {
        return getCountCached(account, dialogId, false, onUpdated);
    }

    /**
     * Cached count; with changesOnly it counts only archived changes
     * (deletions and edits) — exactly what the history list in MODE_ALL
     * shows. Full saved copies (ACTION_SAVED) belong to a different list
     * and must not inflate the counter above that list.
     */
    public static int getCountCached(final int account, final long dialogId, boolean changesOnly, final Runnable onUpdated) {
        final String key = countKey(account, dialogId, changesOnly);
        final Integer cached = countCache.get(key);
        if (cached == null || countDirty.contains(key)) {
            refreshCount(account, dialogId, changesOnly, key, onUpdated);
        }
        return cached == null ? 0 : cached;
    }

    private static void refreshCount(final int account, final long dialogId, boolean changesOnly, final String key, final Runnable onUpdated) {
        if (getInstance() == null || !countLoading.add(key)) {
            return;
        }
        executor.execute(() -> {
            int value = 0;
            try {
                value = getCountForAccount(account, dialogId, changesOnly);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final Integer previous = countCache.put(key, value);
            countDirty.remove(key);
            countLoading.remove(key);
            if (onUpdated != null && (previous == null || previous != value)) {
                AndroidUtilities.runOnUIThread(onUpdated);
            }
        });
    }

    /** Record changes can affect a dialog count and the global total. */
    private static void invalidateCounts(long dialogId) {
        countDirty.addAll(countCache.keySet());
        statsDirty = true;
    }

    /** Снимок размеров хранилища для экрана настроек. Считается в фоне, экран не ждёт. */
    public static class Stats {
        public long databaseSize;
        public int totalEntries;
        public int mediaCount;
        public long mediaSize;
    }

    private static volatile Stats statsCache;
    private static volatile boolean statsDirty = true;
    private static volatile boolean statsLoading;

    public static Stats getStatsCached(final Runnable onUpdated) {
        final Stats cached = statsCache;
        if (cached == null || statsDirty) {
            refreshStats(onUpdated);
        }
        return cached == null ? new Stats() : cached;
    }

    private static void refreshStats(final Runnable onUpdated) {
        if (statsLoading) {
            return;
        }
        statsLoading = true;
        statsDirty = false;
        executor.execute(() -> {
            final Stats stats = new Stats();
            try {
                stats.databaseSize = getDatabaseSize();
                stats.totalEntries = getCount(0);
                stats.mediaCount = getSavedMediaCount();
                stats.mediaSize = getSavedMediaSize();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            statsCache = stats;
            statsLoading = false;
            if (onUpdated != null) {
                AndroidUtilities.runOnUIThread(onUpdated);
            }
        });
    }

    /**
     * Pengram: у ещё не отправленных сообщений номер отрицательный — это черновик
     * загрузки, а не настоящее сообщение собеседника. Такие в историю не берём.
     */
    public static boolean isRealId(Integer id) {
        // Ephemeral IDs occupy a reserved positive range; they are not durable
        // Telegram message IDs and must never enter the deletion archive.
        return id != null && id > 0 && !MessageObject.isEphemeralMessageId(id);
    }

    public static void markDeleted(final int account, final long dialogId, final java.util.Collection<Integer> ids) {
        markDeletedAttempt(account, dialogId, ids, 0);
    }

    private static void markDeletedAttempt(final int account, final long dialogId, final java.util.Collection<Integer> ids, final int attempt) {
        try {
            if (ids == null || ids.isEmpty() || dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) return;
            final ArrayList<Integer> copy = new ArrayList<>(ids);
            final PengramHistory history = getInstance();
            if (history == null) return;
            executor.execute(() -> {
                try {
                    final ArrayList<Integer> committed = new ArrayList<>();
                    final ArrayList<Integer> missingSnapshot = new ArrayList<>();
                    final SQLiteDatabase db = history.getWritableDatabase();
                    db.beginTransaction();
                    try {
                        for (Integer id : copy) {
                            // A deleted marker is meaningful only when its actual snapshot exists.
                            if (isRealId(id) && !isUserDeleted(account, dialogId, id)) {
                                if (hasDeletedSnapshot(account, dialogId, id)) {
                                    insertDeletedMark(db, account, dialogId, id);
                                    committed.add(id);
                                } else {
                                    // Снимок ещё не доехал (другая задача executor-а
                                    // или storage-путь): не теряем метку молча —
                                    // повторяем с задержкой, иначе после перезахода
                                    // удержанное сообщение выглядит обычным.
                                    missingSnapshot.add(id);
                                }
                            }
                        }
                        db.setTransactionSuccessful();
                    } finally {
                        db.endTransaction();
                    }
                    for (Integer id : committed) publishDeletedMark(account, dialogId, id);
                    if (!committed.isEmpty()) notifyMarksChanged();
                    // Снимок может ехать в единственном executor-е за батчами
                    // истории чата минутами: окно повторов — до ~2 минут, не 1.8с.
                    if (!missingSnapshot.isEmpty() && attempt < 10) {
                        final long backoff = Math.min(26000L, 300L << attempt);
                        AndroidUtilities.runOnUIThread(() -> markDeletedAttempt(account, dialogId, missingSnapshot, attempt + 1), backoff);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void insertDeletedMark(SQLiteDatabase db, int account, long dialogId, int id) {
        ContentValues mark = new ContentValues();
        mark.put("account", account);
        mark.put("dialog_id", dialogId);
        mark.put("message_id", id);
        mark.put("date", (int) (System.currentTimeMillis() / 1000L));
        db.insertWithOnConflict(TABLE_MARKS, null, mark, SQLiteDatabase.CONFLICT_REPLACE);
        // insertWithOnConflict возвращает -1 вместо исключения на некоторых сбоях.
        if (android.database.DatabaseUtils.longForQuery(db,
                "SELECT COUNT(*) FROM deleted_marks WHERE account=? AND dialog_id=? AND message_id=?",
                new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(id)}) != 1) {
            throw new IllegalStateException("History mark insert failed");
        }
    }

    private static void publishDeletedMark(int account, long dialogId, int id) {
        if (isUserDeleted(account, dialogId, id)) return;
        synchronized (marksCache) {
            java.util.Set<Integer> set = accountMarks(account).get(dialogId);
            if (set == null) {
                set = newConcurrentMarkSet();
                accountMarks(account).put(dialogId, set);
                fastMarksByDialog.put(marksKey(account, dialogId), set);
            }
            set.add(id);
        }
        loadMarks(account, dialogId, null);
    }

    /**
     * Pengram: отметка «сожжено» — серверная копия одноразового медиа мертва
     * (нажали «Сжечь» или получатель просмотрел), а приватная копия жива и
     * сообщение продолжает показываться. Снимок в архиве не требуется:
     * сообщение не удалено собеседником.
     */
    public static void markBurned(final int account, final long dialogId, final java.util.Collection<Integer> ids) {
        try {
            if (ids == null || ids.isEmpty() || dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) return;
            // Уже помеченные не трогаем: путь восстановления once-медиа в
            // putMessages проходит при каждой синхронизации, и без этого
            // флага каждый раз писалась бы строка и дёргались слушатели.
            final ArrayList<Integer> copy = new ArrayList<>();
            for (Integer id : ids) {
                if (isRealId(id) && !isBurned(account, dialogId, id)) {
                    copy.add(id);
                }
            }
            if (copy.isEmpty()) return;
            final PengramHistory history = getInstance();
            if (history == null) return;
            executor.execute(() -> {
                try {
                    final ArrayList<Integer> committed = new ArrayList<>();
                    final SQLiteDatabase db = history.getWritableDatabase();
                    db.beginTransaction();
                    try {
                        for (Integer id : copy) {
                            if (!isUserDeleted(account, dialogId, id)) {
                                insertBurnedMark(db, account, dialogId, id);
                                committed.add(id);
                            }
                        }
                        db.setTransactionSuccessful();
                    } finally {
                        db.endTransaction();
                    }
                    boolean changed = false;
                    for (Integer id : committed) {
                        changed |= publishBurnedMark(account, dialogId, id);
                    }
                    if (changed) notifyMarksChanged();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void insertBurnedMark(SQLiteDatabase db, int account, long dialogId, int id) {
        ContentValues mark = new ContentValues();
        mark.put("account", account);
        mark.put("dialog_id", dialogId);
        mark.put("message_id", id);
        mark.put("date", (int) (System.currentTimeMillis() / 1000L));
        db.insertWithOnConflict(TABLE_BURNED, null, mark, SQLiteDatabase.CONFLICT_REPLACE);
        // insertWithOnConflict возвращает -1 вместо исключения на некоторых сбоях.
        if (android.database.DatabaseUtils.longForQuery(db,
                "SELECT COUNT(*) FROM burned_marks WHERE account=? AND dialog_id=? AND message_id=?",
                new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(id)}) != 1) {
            throw new IllegalStateException("History burned mark insert failed");
        }
    }

    private static boolean publishBurnedMark(int account, long dialogId, int id) {
        if (isUserDeleted(account, dialogId, id)) return false;
        boolean changed = false;
        synchronized (burnedCache) {
            java.util.Set<Integer> set = accountBurnedMarks(account).get(dialogId);
            if (set == null) {
                set = newConcurrentMarkSet();
                accountBurnedMarks(account).put(dialogId, set);
                fastBurnedByDialog.put(marksKey(account, dialogId), set);
            }
            changed = set.add(id);
        }
        loadBurnedMarks(account, dialogId, null);
        return changed;
    }

    /** быстрая беззамковая проверка по кэшу; кэш подгружается в loadBurnedMarks() при открытии чата */
    public static boolean isBurned(int account, long dialogId, int messageId) {
        if (dialogId == 0) {
            return false;
        }
        final java.util.Set<Integer> set = fastBurnedByDialog.get(marksKey(account, dialogId));
        return set != null && set.contains(messageId);
    }

    public static boolean burnedLoaded(int account, long dialogId) {
        return dialogId != 0 && burnedLoadedDialogs.contains(marksKey(account, dialogId));
    }

    public static void loadBurnedMarks(final int account, final long dialogId, final Runnable done) {
        if (dialogId == 0) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        final Long key = marksKey(account, dialogId);
        if (burnedLoadedDialogs.contains(key)) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        final Long burnedCooldownUntil = burnedLoadCooldownUntil.get(key);
        if (burnedCooldownUntil != null && burnedCooldownUntil > System.currentTimeMillis()) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        final PengramHistory history = getInstance();
        if (history == null) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        if (!burnedLoadingDialogs.add(key)) {
            // Активная загрузка уведомит слушателей по завершении.
            if (done != null) AndroidUtilities.runOnUIThread(done, 50);
            return;
        }
        final long generation = marksCacheGeneration.get();
        try {
            executor.execute(() -> {
                final java.util.Set<Integer> set = newConcurrentMarkSet();
                Cursor c = null;
                boolean querySucceeded = false;
                try {
                    c = history.getReadableDatabase().rawQuery(
                            "SELECT message_id FROM " + TABLE_BURNED + " WHERE account = ? AND dialog_id = ?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)});
                    while (c.moveToNext()) {
                        set.add(c.getInt(0));
                    }
                    querySucceeded = true;
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (c != null) try { c.close(); } catch (Throwable ignore) {}
                }
                boolean published = false;
                synchronized (burnedCache) {
                    java.util.Set<Integer> existing = accountBurnedMarks(account).get(dialogId);
                    if (existing != null) {
                        set.addAll(existing);
                    }
                    if (querySucceeded && generation == marksCacheGeneration.get()) {
                        accountBurnedMarks(account).put(dialogId, set);
                        fastBurnedByDialog.put(key, set);
                        burnedLoadedDialogs.add(key);
                        published = true;
                    } else if (existing != null) {
                        // Сохраняем живые метки, но не заменяем их провальной выборкой.
                        fastBurnedByDialog.put(key, existing);
                    }
                }
                burnedLoadingDialogs.remove(key);
                if (published) {
                    burnedLoadFailures.remove(key);
                    burnedLoadCooldownUntil.remove(key);
                    notifyMarksChanged();
                } else if (querySucceeded) {
                    // Чистка обогнала запрос — перечитать после её записи.
                    // Лимит попыток тот же, что у ветки провалов: без него
                    // спин на generation-чехарде крутится вечно.
                    final Integer previous = burnedLoadFailures.get(key);
                    final int attempt = previous == null ? 1 : previous + 1;
                    burnedLoadFailures.put(key, attempt);
                    if (attempt <= 3) {
                        AndroidUtilities.runOnUIThread(() -> loadBurnedMarks(account, dialogId, null), 50L * attempt);
                    } else {
                        burnedLoadCooldownUntil.put(key, System.currentTimeMillis() + 3000L);
                    }
                } else {
                    final Integer previous = burnedLoadFailures.get(key);
                    final int attempt = previous == null ? 1 : previous + 1;
                    burnedLoadFailures.put(key, attempt);
                    if (attempt <= 3) {
                        AndroidUtilities.runOnUIThread(() -> loadBurnedMarks(account, dialogId, null), 250L * attempt);
                    } else {
                        burnedLoadCooldownUntil.put(key, System.currentTimeMillis() + 3000L);
                    }
                }
                if (done != null) {
                    AndroidUtilities.runOnUIThread(done);
                }
            });
        } catch (Throwable e) {
            burnedLoadingDialogs.remove(key);
            FileLog.e(e);
            if (done != null) AndroidUtilities.runOnUIThread(done);
        }
    }

    /** Секретные и самоуничтожающиеся сообщения не покидают своё исходное хранилище. */
    /** Одноразовое (view-once / самоуничтожающееся после просмотра) медиа: ttl_seconds задан (у голосовых/кружков — 0x7FFFFFFF). */
    public static boolean isOnceMedia(TLRPC.Message message) {
        return message != null && message.media != null && message.media.ttl_seconds != 0;
    }

    public static boolean isArchivableSnapshot(long dialogId, TLRPC.Message message, int action) {
        return message != null && isRealId(message.id) && !DialogObject.isEncryptedDialog(dialogId)
                && !MessageObject.isEphemeral(message)
                && message.ttl_period == 0 && (message.media == null || message.media.ttl_seconds == 0)
                && (action != ACTION_EDITED || !message.edit_hide);
    }

    /** Эфемерное с настоящим содержимым (таймер самоуничтожения, не once-медиа):
     *  при включённой локальной копии не исчезает из чата и не теряет снимок —
     *  у него те же права на призрака, что у обычного сообщения. */
    public static boolean isRetainableEphemeral(long dialogId, TLRPC.Message message) {
        return message != null && isRealId(message.id) && message.action == null
                && !DialogObject.isEncryptedDialog(dialogId)
                && (message.media != null || message.message != null && !message.message.isEmpty())
                && PengramLocalKeep.keepDeletedMessages();
    }

    /**
     * Retention policy for one deletion. A message is kept only if it is safe to
     * persist and, without global local-keep mode, would actually be included in
     * the configured deletion archive. This keeps bot/outgoing exclusions from
     * becoming unmarked cached messages.
     */
    public static boolean canRetainDeletedMessage(int account, long dialogId, TLRPC.Message message) {
        // Одноразовое входящее медиа: в архив снимков оно не попадает (isArchivableSnapshot
        // отсекает TTL), но призраком в чате остаться обязано там же, где остаются обычные
        // удалёнки: локальная копия включена / «сохранить у себя» / keepOnce + сохранение удалённых.
        if (isOnceMedia(message) && !DialogObject.isEncryptedDialog(dialogId)
                && !isUserDeleted(account, dialogId, message.id)) {
            if (PengramLocalKeep.keepDeletedMessages() || isSaveForMyself(account, dialogId, message.id)) {
                return true;
            }
            // тумблер «сохранять одноразовые» — самодостаточное основание в обе
            // стороны: входящее не сгорает у получателя, исходящее не превращается
            // в «истёкшее» у отправителя
            if (!PengramConfig.isKeepingOnceMedia()) {
                return false;
            }
            return PengramConfig.isSavingInBots(account) || !isBotDialog(account, dialogId);
        }
        if (isUserDeleted(account, dialogId, message.id)) {
            return false;
        }
        if (!isArchivableSnapshot(dialogId, message, ACTION_DELETED)) {
            // неархивируемое обычное (эфемерное с содержимым) при локальной копии
            // тоже удерживается призраком — иначе оно молча сгорит вместе со строкой
            return isRetainableEphemeral(dialogId, message);
        }
        if (PengramLocalKeep.keepDeletedMessages()) {
            return true;
        }
        if (isSaveForMyself(account, dialogId, message.id)) {
            return true;
        }
        if (!PengramConfig.isSavingDeleted(account)) {
            return false;
        }
        if (!PengramConfig.isSavingInBots(account) && isBotDialog(account, dialogId)) {
            return false;
        }
        return !message.out || PengramConfig.isSavingOutgoing(account);
    }

    private static boolean isBotDialog(int account, long dialogId) {
        if (dialogId <= 0) return false;
        try {
            final TLGen_User user = MessagesController.getInstance(account).getUser(dialogId);
            return user != null && user.bot;
        } catch (Throwable ignore) {
            return false;
        }
    }

    /** Снимок только из уже имеющейся памяти. Не загружает сообщения/медиа из сети. */
    public static boolean saveDeletedSnapshot(int account, long dialogId, TLRPC.Message message) {
        try {
            // Гейт — единая политика удержания, а не «архивируемости»: раньше
            // здесь стоял isArchivableSnapshot, из-за чего одноразовое медиа
            // (TTL ⇒ никогда не архивируемо) и эфемерное не получали снимок на
            // UI-пути живого удаления и пропадали из открытого чата до
            // переоткрытия, хотя storage их удерживал.
            if (!canRetainDeletedMessage(account, dialogId, message)) return false;
            final byte[] data = serialize(message);
            if (data == null) return false;
            final long from = message.from_id == null ? dialogId : DialogObject.getPeerDialogId(message.from_id);
            save(account, dialogId, message.id, from, message.date, ACTION_DELETED,
                    describe(message), null, message.out, data);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    /** быстрая беззамковая проверка по кэшу; кэш подгружается в loadMarks() при открытии чата */
    public static boolean isMarkedDeleted(int account, long dialogId, int messageId) {
        if (dialogId == 0) {
            return false;
        }
        final java.util.Set<Integer> set = fastMarksByDialog.get(marksKey(account, dialogId));
        return set != null && set.contains(messageId);
    }

    /** успели ли подгрузить метки этого диалога (до этого «не удалено» ничего не значит) */
    public static boolean marksLoaded(int account, long dialogId) {
        return marksLoadedDialogs.contains(marksKey(account, dialogId));
    }

    public static boolean hasMarks(int account, long dialogId) {
        final java.util.Set<Integer> set = fastMarksByDialog.get(marksKey(account, dialogId));
        return set != null && !set.isEmpty();
    }

    /**
     * Pengram: нужен ли merge призраков для диалога. Пока метки не загружены —
     * да (снимки ищутся напрямую); загружены и пусты — нет: снимков в диалоге
     * точно нет (loadMarks лечит метки из самих снимков), запрос в базу на
     * каждой загрузке батча не нужен.
     */
    public static boolean shouldMergeDeletedSnapshots(int account, long dialogId) {
        final Long key = marksKey(account, dialogId);
        if (!marksLoadedDialogs.contains(key)) {
            return true;
        }
        final java.util.Set<Integer> set = fastMarksByDialog.get(key);
        return set != null && !set.isEmpty();
    }

    /** Подгружает метки диалога; failed reads remain retryable and never mean "no marks". */
    public static void loadMarks(final int account, final long dialogId, final Runnable done) {
        if (dialogId == 0) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        final Long key = marksKey(account, dialogId);
        // Повторный проход после кулдауна обязателен: heal добирает снимки,
        // опоздавшие в executor уже после первой загрузки (иначе призрак
        // после перезахода в чат выглядел обычным до перезапуска процесса).
        final Long marksCooldownUntil = marksLoadCooldownUntil.get(key);
        if (marksCooldownUntil != null && marksCooldownUntil > System.currentTimeMillis()) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        final PengramHistory history = getInstance();
        if (history == null) {
            if (done != null) AndroidUtilities.runOnUIThread(done);
            return;
        }
        if (!marksLoadingDialogs.add(key)) {
            // The active load will notify listeners on completion. This callback
            // is only an adapter repaint, so it is safe to run without waiting.
            if (done != null) AndroidUtilities.runOnUIThread(done, 50);
            return;
        }
        final long generation = marksCacheGeneration.get();
        try {
            executor.execute(() -> {
                final java.util.Set<Integer> set = newConcurrentMarkSet();
                Cursor c = null;
                boolean querySucceeded = false;
                try {
                    // Таблица меток авторитетна сама по себе: метка пишется только
                    // при существующем снимке (или heal-ом по нему), а JOIN на снимок
                    // терял метки, записанные storage-путём раньше снимка, — призрак
                    // воскресал обычным. Heal по снимкам ниже — второй источник.
                    c = history.getReadableDatabase().rawQuery(
                            "SELECT m.message_id FROM " + TABLE_MARKS + " m WHERE m.account = ? AND m.dialog_id = ?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)});
                    while (c.moveToNext()) {
                        set.add(c.getInt(0));
                    }
                    querySucceeded = true;
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (c != null) try { c.close(); } catch (Throwable ignore) {}
                }
                // Pengram: самолечение меток. Призраки, удержанные до
                // появления таблицы меток (или потерявшие метку), иначе
                // навсегда рисовались бы живыми сообщениями со всеми
                // живыми действиями. Добираем id из архива и дописываем
                // метки. data IS NOT NULL здесь НЕ требуем: у призраков,
                // удержанных до схемы v3, строки лежат без сериализованного
                // снимка, но сама строка action=0 доказывает удаление, а
                // содержимое для чата берётся из базы Telegram, не из снимка.
                final java.util.HashSet<Integer> healed = new java.util.HashSet<>();
                Cursor hc = null;
                try {
                    hc = history.getReadableDatabase().rawQuery(
                            "SELECT DISTINCT message_id FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND action = ?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(ACTION_DELETED)});
                    while (hc.moveToNext()) {
                        final int mid = hc.getInt(0);
                        if (isRealId(mid) && !set.contains(mid) && !isUserDeleted(account, dialogId, mid)) {
                            healed.add(mid);
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (hc != null) try { hc.close(); } catch (Throwable ignore) {}
                }
                if (!healed.isEmpty()) {
                    set.addAll(healed);
                    try {
                        final SQLiteDatabase db = history.getWritableDatabase();
                        db.beginTransaction();
                        try {
                            // Пакетно и без COUNT-проверки на строку: транзакция
                            // атомарна, а недовставленное доберёт следующий heal.
                            for (Integer mid : healed) {
                                ContentValues mark = new ContentValues();
                                mark.put("account", account);
                                mark.put("dialog_id", dialogId);
                                mark.put("message_id", mid);
                                mark.put("date", (int) (System.currentTimeMillis() / 1000L));
                                db.insertWithOnConflict(TABLE_MARKS, null, mark, SQLiteDatabase.CONFLICT_REPLACE);
                            }
                            db.setTransactionSuccessful();
                        } finally {
                            db.endTransaction();
                        }
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
                boolean published = false;
                synchronized (marksCache) {
                    java.util.Set<Integer> existing = accountMarks(account).get(dialogId);
                    if (existing != null) {
                        set.addAll(existing);
                    }
                    if (querySucceeded && generation == marksCacheGeneration.get()) {
                        accountMarks(account).put(dialogId, set);
                        fastMarksByDialog.put(key, set);
                        marksLoadedDialogs.add(key);
                        published = true;
                    } else if (existing != null) {
                        // Preserve live marks, but do not replace them with a
                        // failed or invalidated DB result.
                        fastMarksByDialog.put(key, existing);
                    }
                }
                marksLoadingDialogs.remove(key);
                if (published) {
                    marksLoadFailures.remove(key);
                    marksLoadCooldownUntil.put(key, System.currentTimeMillis() + 15000L);
                    notifyMarksChanged();
                } else if (querySucceeded) {
                    // A clear/unmark raced this query. Re-read after its queued
                    // database write so stale marks cannot be resurrected.
                    // Bound the retry like the failure path: under generation
                    // churn an unbounded 50ms reschedule spun forever,
                    // hammering the DB and repainting the chat.
                    final Integer previous = marksLoadFailures.get(key);
                    final int attempt = previous == null ? 1 : previous + 1;
                    marksLoadFailures.put(key, attempt);
                    if (attempt <= 3) {
                        AndroidUtilities.runOnUIThread(() -> loadMarks(account, dialogId, null), 50L * attempt);
                    } else {
                        marksLoadCooldownUntil.put(key, System.currentTimeMillis() + 3000L);
                    }
                } else {
                    final Integer previous = marksLoadFailures.get(key);
                    final int attempt = previous == null ? 1 : previous + 1;
                    marksLoadFailures.put(key, attempt);
                    if (attempt <= 3) {
                        AndroidUtilities.runOnUIThread(() -> loadMarks(account, dialogId, null), 250L * attempt);
                    } else {
                        marksLoadCooldownUntil.put(key, System.currentTimeMillis() + 3000L);
                    }
                }
                if (done != null) {
                    AndroidUtilities.runOnUIThread(done);
                }
            });
        } catch (Throwable e) {
            marksLoadingDialogs.remove(key);
            FileLog.e(e);
            if (done != null) AndroidUtilities.runOnUIThread(done);
        }
    }

    /**
     * Pengram: снимки удалённых сообщений в окне id (account+dialog) — для merge
     * призраков при загрузке чата: строка могла быть удалена storage штатно
     * (каналы/гонки удержания), призрак пересобирается из снимка на каждом входе.
     */
    public static ArrayList<Entry> getDeletedSnapshotsInRange(int account, long dialogId, int minId, int maxId, int limit) {
        final ArrayList<Entry> result = new ArrayList<>();
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0 || minId <= 0 || maxId < minId) {
            return result;
        }
        if (!warmedUp) {
            // База ещё открывается/мигрирует в фоне: не платим открытием на
            // главном потоке, призрак достроится на следующей загрузке батча.
            warmUp();
            return result;
        }
        final PengramHistory history = getInstance();
        if (history == null) {
            return result;
        }
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT message_id, data FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND action = ? AND data IS NOT NULL AND message_id >= ? AND message_id <= ? ORDER BY message_id DESC LIMIT ?",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(ACTION_DELETED),
                            String.valueOf(minId), String.valueOf(maxId), String.valueOf(Math.max(1, Math.min(500, limit)))});
            while (c.moveToNext()) {
                final Entry entry = new Entry();
                entry.messageId = c.getInt(0);
                entry.data = c.getBlob(1);
                result.add(entry);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return result;
    }

    public static void unmarkDeleted(final int account, final long dialogId, final java.util.Collection<Integer> ids) {
        if (dialogId == 0 || ids == null || ids.isEmpty()) {
            return;
        }
        final ArrayList<Integer> copy = new ArrayList<>(ids);
        marksCacheGeneration.incrementAndGet();
        synchronized (marksCache) {
            java.util.Set<Integer> set = accountMarks(account).get(dialogId);
            if (set != null) {
                set.removeAll(copy);
            }
        }
        notifyMarksChanged();
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                history.getWritableDatabase().delete(TABLE_MARKS,
                        "account = ? AND dialog_id = ? AND message_id IN (" + TextUtils.join(",", copy) + ")",
                        new String[]{String.valueOf(account), String.valueOf(dialogId)});
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** Clear only this account's deletion marks; dialog IDs repeat across accounts. */
    public static void clearMarks(final int account, final long dialogId) {
        marksCacheGeneration.incrementAndGet();
        synchronized (marksCache) {
            if (dialogId == 0) {
                marksCache.remove(account);
            } else {
                accountMarks(account).remove(dialogId);
                fastMarksByDialog.remove(marksKey(account, dialogId));
            }
            if (dialogId == 0) {
                forgetLoadedMarks(account);
            } else {
                marksLoadedDialogs.remove(marksKey(account, dialogId));
            }
        }
        synchronized (burnedCache) {
            if (dialogId == 0) {
                burnedCache.remove(account);
                forgetLoadedBurned(account);
            } else {
                accountBurnedMarks(account).remove(dialogId);
                fastBurnedByDialog.remove(marksKey(account, dialogId));
                burnedLoadedDialogs.remove(marksKey(account, dialogId));
            }
        }
        notifyMarksChanged();
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                if (dialogId == 0) {
                    history.getWritableDatabase().delete(TABLE_MARKS, "account = ?",
                            new String[]{String.valueOf(account)});
                    history.getWritableDatabase().delete(TABLE_BURNED, "account = ?",
                            new String[]{String.valueOf(account)});
                } else {
                    history.getWritableDatabase().delete(TABLE_MARKS, "account = ? AND dialog_id = ?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)});
                    history.getWritableDatabase().delete(TABLE_BURNED, "account = ? AND dialog_id = ?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)});
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** Purge the logged-out account's captured messages before its slot is reused. */
    public static void clearAccount(int account) {
        marksCacheGeneration.incrementAndGet();
        synchronized (marksCache) {
            marksCache.remove(account);
            forgetLoadedMarks(account);
        }
        synchronized (burnedCache) {
            burnedCache.remove(account);
            forgetLoadedBurned(account);
        }
        for (String key : pendingEdits.keySet()) {
            if (key.startsWith(account + ":")) pendingEdits.remove(key);
        }
        PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                SQLiteDatabase db = history.getWritableDatabase();
                String[] args = {String.valueOf(account)};
                final java.util.HashSet<String> files = collectMediaPaths(db, "account = ?", args);
                db.beginTransaction();
                try {
                    db.delete(TABLE, "account = ?", args);
                    db.delete(TABLE_MARKS, "account = ?", args);
                    db.delete(TABLE_BURNED, "account = ?", args);
                    db.delete(TABLE_PENDING, "account = ?", args);
                    db.delete("peer_meta_account", "account = ?", args);
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
                cleanupUnreferencedMedia(db, files);
                invalidateCounts(0);
                notifyChanged();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    // ------------------------------- «я удалил сам»: такие сообщения реально удаляем

    // Telegram message IDs are not globally unique (notably across channels). Scope
    // transient deletion guards by account + dialog + ID to avoid cross-chat false skips.
    private static final java.util.HashMap<String, Long> userDeletedGuard = new java.util.HashMap<>();
    private static final java.util.HashMap<String, Long> saveForMyself = new java.util.HashMap<>();
    private static String guardKey(int account, long dialogId, int messageId) {
        return account + ":" + dialogId + ":" + messageId;
    }
    private static final long GUARD_TTL = 120_000L;
    /** «сохранить у себя» живёт дольше: сервер может прислать апдейт об удалении с задержкой */
    private static final long SAVE_TTL = 15 * 60_000L;

    /**
     * Пользователь сам удалил эти сообщения — удаляем по-настоящему.
     * Важно: это снимает прошлую пометку «сохранить у себя», иначе
     * повторное удаление уже сохранённой «удалёнки» ничего бы не сделало.
     */
    public static void guardUserDeleted(int account, long dialogId, java.util.Collection<Integer> ids) {
        if (ids == null || dialogId == 0) return;
        final long now = System.currentTimeMillis();
        synchronized (userDeletedGuard) {
            cleanupGuard(now);
            for (Integer id : ids) {
                if (id != null) {
                    final String key = guardKey(account, dialogId, id);
                    userDeletedGuard.put(key, now);
                    saveForMyself.remove(key);
                }
            }
        }
    }

    /** пользователь удалил, но попросил оставить копию у себя */
    public static void guardSaveForMyself(int account, long dialogId, java.util.Collection<Integer> ids) {
        if (ids == null || dialogId == 0) return;
        final long now = System.currentTimeMillis();
        synchronized (userDeletedGuard) {
            cleanupGuard(now);
            for (Integer id : ids) {
                if (id != null) {
                    final String key = guardKey(account, dialogId, id);
                    saveForMyself.put(key, now);
                    userDeletedGuard.remove(key);
                }
            }
        }
    }

    /** снять любые пометки (например, сообщение больше не существует) */
    public static void forgetGuard(int account, long dialogId, java.util.Collection<Integer> ids) {
        if (ids == null || dialogId == 0) return;
        synchronized (userDeletedGuard) {
            for (Integer id : ids) {
                if (id != null) {
                    final String key = guardKey(account, dialogId, id);
                    userDeletedGuard.remove(key);
                    saveForMyself.remove(key);
                }
            }
        }
    }

    private static void cleanupGuard(long now) {
        java.util.Iterator<java.util.Map.Entry<String, Long>> it = userDeletedGuard.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<String, Long> e = it.next();
            if (now - e.getValue() > GUARD_TTL) {
                it.remove();
            }
        }
        java.util.Iterator<java.util.Map.Entry<String, Long>> it2 = saveForMyself.entrySet().iterator();
        while (it2.hasNext()) {
            java.util.Map.Entry<String, Long> e = it2.next();
            if (now - e.getValue() > SAVE_TTL) {
                it2.remove();
            }
        }
    }

    public static boolean isUserDeleted(int account, long dialogId, int messageId) {
        synchronized (userDeletedGuard) {
            final Long ts = userDeletedGuard.get(guardKey(account, dialogId, messageId));
            return ts != null && System.currentTimeMillis() - ts <= GUARD_TTL;
        }
    }

    public static boolean isSaveForMyself(int account, long dialogId, int messageId) {
        synchronized (userDeletedGuard) {
            final Long ts = saveForMyself.get(guardKey(account, dialogId, messageId));
            return ts != null && System.currentTimeMillis() - ts <= SAVE_TTL;
        }
    }

    /** решаем, оставлять ли сообщения в чате вместо удаления */
    public static boolean shouldKeep(int account, long dialogId, java.util.Collection<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return false;
        }
        boolean anyReal = false;
        for (Integer id : ids) {
            if (isRealId(id)) {
                anyReal = true;
                break;
            }
        }
        if (!anyReal) {
            // отменённая отправка: сообщения ещё не существовало, хранить нечего
            return false;
        }
        boolean anySaveForMyself = false;
        boolean anyUserDeleted = false;
        synchronized (userDeletedGuard) {
            cleanupGuard(System.currentTimeMillis());
            for (Integer id : ids) {
                if (!isRealId(id)) continue;
                final String key = guardKey(account, dialogId, id);
                if (saveForMyself.containsKey(key)) anySaveForMyself = true;
                if (userDeletedGuard.containsKey(key)) anyUserDeleted = true;
            }
        }
        // явное «удалить» всегда сильнее, чем прошлое «сохранить у себя»
        if (anyUserDeleted) {
            return false;
        }
        if (anySaveForMyself) {
            return true;
        }
        return PengramConfig.isKeepingDeletedInChat(account);
    }

    /**
     * Умная выборочная зачистка «не сохраняя локально»: удаляет ВСЕ записи своих БД
     * об указанных сообщениях — архив (ACTION_SAVED/DELETED/EDITED: удалённые версии,
     * старые редакции с prev-данными), очередь pending_edits и метки deleted_marks —
     * по чанкам, а затем дочищает файлы копий вложений (prev_media_path/attach_path),
     * счётчики и кэш меток. Вызывается, когда пользователь явно попросил удалить
     * «не сохраняя локально»: ни новым записям (гард {@link #guardUserDeleted}),
     * ни уже накопленным копиям не остаться в локальной истории.
     */
    public static void purgeMessages(final int account, final long dialogId, final java.util.Collection<Integer> messageIds) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || messageIds == null || messageIds.isEmpty()) return;
        if (dialogId == 0) return;
        final PengramHistory history = getInstance();
        if (history == null) return;
        final java.util.ArrayList<Integer> ids = new java.util.ArrayList<>(messageIds.size());
        for (Integer id : messageIds) {
            if (id != null && id > 0) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) return;
        executor.execute(() -> {
            try {
                final SQLiteDatabase db = history.getWritableDatabase();
                final java.util.HashSet<String> files = new java.util.HashSet<>();
                final ArrayList<long[]> ghostPairs = new ArrayList<>();
                db.beginTransaction();
                try {
                    final int chunkSize = 400;
                    for (int offset = 0; offset < ids.size(); offset += chunkSize) {
                        final int end = Math.min(offset + chunkSize, ids.size());
                        final StringBuilder placeholders = new StringBuilder();
                        final String[] whereArgs = new String[end - offset + 2];
                        whereArgs[0] = String.valueOf(account);
                        whereArgs[1] = String.valueOf(dialogId);
                        for (int i = offset; i < end; i++) {
                            if (i > offset) {
                                placeholders.append(',');
                            }
                            placeholders.append('?');
                            whereArgs[i - offset + 2] = String.valueOf(ids.get(i));
                        }
                        final String where = "account = ? AND dialog_id = ? AND message_id IN (" + placeholders + ")";
                        // Кандидатов на удаление файлов собираем ДО вырезания строк —
                        // после удаления пути уже не прочитать.
                        ghostPairs.addAll(collectDeletedPairs(db,
                                "SELECT dialog_id, message_id FROM " + TABLE + " WHERE " + where + " AND action = " + ACTION_DELETED, whereArgs));
                        files.addAll(collectMediaPaths(db, where, whereArgs));
                        try (Cursor c = db.rawQuery("SELECT attach_path FROM " + TABLE_PENDING + " WHERE " + where, whereArgs)) {
                            while (c.moveToNext()) {
                                final String path = c.getString(0);
                                if (!TextUtils.isEmpty(path)) {
                                    files.add(path);
                                }
                            }
                        }
                        db.delete(TABLE, where, whereArgs);
                        db.delete(TABLE_PENDING, where, whereArgs);
                        db.delete(TABLE_MARKS, where, whereArgs);
                        db.delete(TABLE_BURNED, where, whereArgs);
                    }
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
                forgetCommittedMarks(account, dialogId);
                cascadeDeleteGhosts(account, ghostPairs);
                cleanupUnreferencedMedia(db, files);
                invalidateCounts(dialogId);
                notifyChanged();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /**
     * Pengram: повторное удаление уже помеченного «призрака».
     *
     * <p>Обычный диалог удаления без галочки «сохранить у себя» намеренно не
     * ставит жёсткий guard: решает глобальная политика удержания, и для
     * первого удаления это правильно. Но если сообщение УЖЕ помечено
     * удалённым (или сожжённым) и удержано в чате, повторное удаление,
     * которое делает пользователь, обязано сносить его полностью — иначе
     * призрака не убрать вообще никак: каждый раз storage-гейт удержания
     * возвращает его в чат. Поэтому здесь: только уже помеченные id получают
     * guardUserDeleted (гейт отпускает) + purgeMessages (снимок, метки и
     * копии медиа из локальной истории тоже удаляются). Глобальная политика
     * для всех остальных сообщений не тронута.
     */
    public static void purgeAlreadyDeletedGhosts(final int account, final long dialogId, final java.util.Collection<Integer> ids) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0
                || ids == null || ids.isEmpty() || DialogObject.isEncryptedDialog(dialogId)) {
            return;
        }
        final ArrayList<Integer> ghosts = new ArrayList<>();
        for (Integer id : ids) {
            if (id != null && isRealId(id)
                    && (isMarkedDeleted(account, dialogId, id) || isBurned(account, dialogId, id))) {
                ghosts.add(id);
            }
        }
        if (ghosts.isEmpty()) {
            return;
        }
        guardUserDeleted(account, dialogId, ghosts);
        purgeMessages(account, dialogId, ghosts);
    }

    /**
     * Pengram: оставлять ли сообщения видимыми в чате.
     *
     * <p>Кроме «слежки» за удалёнными есть локальная копия: пока она включена,
     * ничего из уже увиденного не исчезает. Раньше два этих механизма жили
     * раздельно, и при включённой локальной копии апдейт об удалении вообще не
     * доходил до разбора — сообщение оставалось в чате, но без метки и без
     * прозрачности. Теперь оба идут одним путём: остаётся и помечается.
     *
     * <p>Явное «удалить у себя» по-прежнему сильнее любой настройки.
     */
    public static boolean keepInChat(int account, long dialogId, java.util.Collection<Integer> ids) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0
                || DialogObject.isEncryptedDialog(dialogId) || ids == null || ids.isEmpty()) {
            return false;
        }
        // Do not partially keep a batch containing local drafts or ephemeral IDs.
        // Callers that support partial retention must filter those IDs first.
        for (Integer id : ids) {
            if (!isRealId(id)) {
                return false;
            }
        }
        synchronized (userDeletedGuard) {
            cleanupGuard(System.currentTimeMillis());
            for (Integer id : ids) {
                if (isRealId(id) && userDeletedGuard.containsKey(guardKey(account, dialogId, id))) {
                    return false;
                }
            }
        }
        return PengramLocalKeep.keepDeletedMessages() || shouldKeep(account, dialogId, ids);
    }

    /**
     * Pengram: нужно ли вообще знать про удаления в этом аккаунте — то есть
     * читать и писать метки. Метки нужны и «слежке», и локальной копии, и
     * одноразовому медиа: его призраки удерживаются тумблером сохранения
     * одноразовых сами по себе, и без меток после перезахода в чат они
     * выглядели обычными сообщениями (значок и затухание пропадали).
     */
    public static boolean marksEnabled(int account) {
        return PengramLocalKeep.keepDeletedMessages() || PengramConfig.isSavingDeleted(account)
                || PengramConfig.isKeepingOnceMedia();
    }

    /** последний сохранённый вариант текста этого сообщения (для цепочки правок) */
    public static String getLastKnownText(int account, long dialogId, int messageId) {
        final PengramHistory history = getInstance();
        if (history == null) return null;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT text FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND message_id = ? ORDER BY id DESC LIMIT 1",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(messageId)});
            if (c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return null;
    }

    // ------------------------------------------------------------------ чтение

    /** Lightweight search for the ordinary chat search: scoped to account and dialog(s).
     * No media BLOB is read or decoded on the UI thread. SQL wildcards are literal. */
    public static ArrayList<Entry> searchDeleted(int account, long dialogId, long mergeDialogId, String query, int limit) {
        ArrayList<Entry> result = new ArrayList<>();
        PengramHistory history = getInstance();
        if (history == null || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT
                || dialogId == 0 || TextUtils.isEmpty(query)) return result;
        final int wanted = Math.max(1, Math.min(200, limit));
        final String needle = query.toLowerCase(Locale.ROOT);
        final String escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        boolean unicode = PengramSmartSearch.requiresSmartArchiveScan(query);
        for (int i = 0; i < query.length(); i++) {
            if (query.charAt(i) > 127) { unicode = true; break; }
        }
        long beforeId = Long.MAX_VALUE;
        int beforeDate = Integer.MAX_VALUE;
        try {
            boolean more;
            do {
                int scanned = 0;
                final ArrayList<String> args = new ArrayList<>();
                args.add(String.valueOf(account));
                args.add(String.valueOf(dialogId));
                args.add(String.valueOf(mergeDialogId));
                args.add(String.valueOf(ACTION_DELETED));
                args.add(String.valueOf(beforeDate));
                args.add(String.valueOf(beforeDate));
                args.add(String.valueOf(beforeId));
                if (!unicode) {
                    args.add("%" + escaped + "%");
                    args.add("%" + escaped + "%");
                }
                final int page = unicode ? 256 : wanted;
                final String sql = "SELECT id, account, dialog_id, message_id, from_id, date, saved_at, action, text, prev_text, out "
                        + "FROM history WHERE account = ? AND (dialog_id = ? OR dialog_id = ?) AND action = ? "
                        + "AND (date < ? OR (date = ? AND id < ?)) "
                        + (unicode ? "" : "AND (text LIKE ? ESCAPE '\\' OR prev_text LIKE ? ESCAPE '\\') ")
                        + "ORDER BY date DESC, id DESC LIMIT " + page;
                try (Cursor c = history.getReadableDatabase().rawQuery(sql, args.toArray(new String[0]))) {
                    while (c.moveToNext() && result.size() < wanted) {
                        scanned++;
                        beforeDate = c.getInt(5);
                        beforeId = c.getLong(0);
                        String text = c.getString(8), previous = c.getString(9);
                        long rowFromId = c.getLong(4);
                        if (unicode && !(text != null && text.toLowerCase(Locale.ROOT).contains(needle))
                                && !(previous != null && previous.toLowerCase(Locale.ROOT).contains(needle))
                                && !PengramSmartSearch.matchesArchiveText(text, previous,
                                        resolveCachedPeerName(account, rowFromId != 0 ? rowFromId : c.getLong(2)), query)) continue;
                        Entry e = new Entry();
                        e.rowId = c.getLong(0); e.account = c.getInt(1); e.dialogId = c.getLong(2);
                        e.messageId = c.getInt(3); e.fromId = rowFromId; e.date = c.getInt(5);
                        e.savedAt = c.getInt(6); e.action = c.getInt(7); e.text = text;
                        e.prevText = previous; e.out = c.getInt(10) != 0;
                        result.add(e);
                    }
                }
                more = unicode && scanned == page && result.size() < wanted;
            } while (more);
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return result;
    }

    private static String resolveCachedPeerName(int account, long peerId) {
        if (peerId == 0 || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return null;
        }
        try {
            final MessagesController mc = MessagesController.getInstance(account);
            if (peerId > 0) {
                final TLGen_User u = mc.getUser(peerId);
                return u != null ? UserObject.getUserName(u) : null;
            } else {
                final TLGen_Chat chat = mc.getChat(-peerId);
                return chat != null ? chat.title : null;
            }
        } catch (Throwable ignore) {
            return null;
        }
    }

    /** Подгружает в {@link MessagesController} авторов архивных записей диалога (для аватарок и поиска по имени). */
    public static void preloadDialogSenders(int account, long dialogId) {
        if (dialogId == 0 || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        final PengramHistory history = getInstance();
        if (history == null) {
            return;
        }
        final java.util.HashSet<Long> ids = new java.util.HashSet<>();
        ids.add(dialogId);
        try (Cursor c = history.getReadableDatabase().rawQuery(
                "SELECT DISTINCT from_id FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND from_id != 0 LIMIT 250",
                new String[]{String.valueOf(account), String.valueOf(dialogId)})) {
            while (c.moveToNext()) {
                final long fid = c.getLong(0);
                if (fid != 0) {
                    ids.add(fid);
                }
            }
        } catch (Throwable ignore) {
        }
        PengramSenderHydrator.preloadPeersBlocking(account, ids);
    }

    public interface PageCallback {
        void loaded(ArrayList<Entry> entries, int total, boolean failed);
    }

    /** Ограниченная страница лёгких строк: blob не читается для глобального списка. */
    public static void loadArchivePage(int account, long dialogId, int filter, long beforeId, int limit, PageCallback callback) {
        executor.execute(() -> {
            final ArrayList<Entry> rows = new ArrayList<>();
            int total = 0;
            boolean failed = false;
            try {
                final PengramHistory history = getInstance();
                if (history == null || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) throw new IllegalArgumentException("History account unavailable");
                final SQLiteDatabase db = history.getReadableDatabase();
                String where = "account = ?";
                final ArrayList<String> args = new ArrayList<>();
                args.add(String.valueOf(account));
                if (dialogId != 0) { where += " AND dialog_id = ?"; args.add(String.valueOf(dialogId)); }
                if (filter == FILTER_CHANGES) {
                    where += " AND action IN (?, ?)";
                    args.add(String.valueOf(ACTION_DELETED));
                    args.add(String.valueOf(ACTION_EDITED));
                } else if (filter == FILTER_DELETED || filter == FILTER_EDITED || filter == FILTER_SAVED) {
                    where += " AND action = ?";
                    args.add(String.valueOf(filter == FILTER_DELETED ? ACTION_DELETED
                            : filter == FILTER_EDITED ? ACTION_EDITED : ACTION_SAVED));
                }
                total = (int) android.database.DatabaseUtils.longForQuery(db, "SELECT COUNT(*) FROM history WHERE " + where, args.toArray(new String[0]));
                where += " AND id < ?"; args.add(String.valueOf(beforeId));
                try (Cursor c = db.rawQuery("SELECT id, account, dialog_id, message_id, from_id, date, saved_at, action, text, prev_text, out FROM history WHERE "
                        + where + " ORDER BY id DESC LIMIT " + Math.max(1, Math.min(200, limit)), args.toArray(new String[0]))) {
                    while (c.moveToNext()) {
                        Entry e = new Entry();
                        e.rowId = c.getLong(0); e.account = c.getInt(1); e.dialogId = c.getLong(2);
                        e.messageId = c.getInt(3); e.fromId = c.getLong(4); e.date = c.getInt(5);
                        e.savedAt = c.getInt(6); e.action = c.getInt(7); e.text = c.getString(8);
                        e.prevText = c.getString(9); e.out = c.getInt(10) != 0; rows.add(e);
                    }
                }
            } catch (Throwable e) { FileLog.e(e); failed = true; }
            final int count = total;
            final boolean error = failed;
            AndroidUtilities.runOnUIThread(() -> callback.loaded(rows, count, error));
        });
    }

    /** Read one archived search hit, including its original TL snapshot, on a worker. */
    public static Entry getDeletedEntry(int account, long rowId) {
        PengramHistory history = getInstance();
        if (history == null || rowId <= 0 || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return null;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT id, account, dialog_id, message_id, from_id, date, saved_at, action, text, prev_text, out, data, prev_data, prev_media_path " +
                            "FROM " + TABLE + " WHERE account = ? AND id = ? AND action = ? LIMIT 1",
                    new String[]{String.valueOf(account), String.valueOf(rowId), String.valueOf(ACTION_DELETED)});
            if (!c.moveToFirst()) return null;
            Entry e = new Entry();
            e.rowId = c.getLong(0);
            e.account = c.getInt(1);
            e.dialogId = c.getLong(2);
            e.messageId = c.getInt(3);
            e.fromId = c.getLong(4);
            e.date = c.getInt(5);
            e.savedAt = c.getInt(6);
            e.action = c.getInt(7);
            e.text = c.getString(8);
            e.prevText = c.getString(9);
            e.out = c.getInt(10) != 0;
            e.data = c.getBlob(11);
            e.prevData = c.getBlob(12);
            e.prevMediaPath = c.getString(13);
            return e;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (c != null) c.close();
        }
    }

    /** Stream deleted snapshots for one account/dialog without materialising the whole history. */
    public interface DeletedVisitor {
        void visit(Entry entry) throws Exception;
    }

    public static void forEachDeleted(int account, long dialogId, DeletedVisitor visitor) throws Exception {
        PengramHistory history = getInstance();
        if (history == null) return;
        long lastRow = 0;
        while (true) {
            // Release the SQLite cursor before the visitor downloads media. Holding a read
            // transaction across a long download would block local history writes.
            ArrayList<Entry> batch = new ArrayList<>(64);
            Cursor c = null;
            try {
                c = history.getReadableDatabase().rawQuery(
                        "SELECT id, account, dialog_id, message_id, from_id, date, saved_at, action, text, prev_text, out, data FROM " + TABLE +
                        " WHERE account = ? AND dialog_id = ? AND action = ? AND id > ? ORDER BY id ASC LIMIT 64",
                        new String[]{String.valueOf(account), String.valueOf(dialogId),
                                String.valueOf(ACTION_DELETED), String.valueOf(lastRow)});
                while (c.moveToNext()) {
                    Entry e = new Entry();
                    e.rowId = c.getLong(0);
                    e.account = c.getInt(1);
                    e.dialogId = c.getLong(2);
                    e.messageId = c.getInt(3);
                    e.fromId = c.getLong(4);
                    e.date = c.getInt(5);
                    e.savedAt = c.getInt(6);
                    e.action = c.getInt(7);
                    e.text = c.getString(8);
                    e.prevText = c.getString(9);
                    e.out = c.getInt(10) != 0;
                    e.data = c.getBlob(11);
                    batch.add(e);
                }
            } finally {
                if (c != null) c.close();
            }
            if (batch.isEmpty()) break;
            for (Entry entry : batch) visitor.visit(entry);
            lastRow = batch.get(batch.size() - 1).rowId;
        }
    }

    /** Archive queries always belong to one Telegram account. */
    public static ArrayList<Entry> getEntries(long dialogId, int filter, int limit, String query, int messageId, boolean ascending, int account) {
        ArrayList<Entry> result = new ArrayList<>();
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return result;
        final PengramHistory history = getInstance();
        if (history == null) return result;
        Cursor c = null;
        try {
            StringBuilder where = new StringBuilder("account = ?");
            ArrayList<String> args = new ArrayList<>();
            args.add(String.valueOf(account));
            if (dialogId != 0) {
                if (where.length() > 0) where.append(" AND ");
                where.append("dialog_id = ?");
                args.add(String.valueOf(dialogId));
            }
            if (filter == FILTER_CHANGES) {
                if (where.length() > 0) where.append(" AND ");
                where.append("action IN (?, ?)");
                args.add(String.valueOf(ACTION_DELETED));
                args.add(String.valueOf(ACTION_EDITED));
            } else if (filter == FILTER_DELETED || filter == FILTER_EDITED || filter == FILTER_SAVED) {
                if (where.length() > 0) where.append(" AND ");
                where.append("action = ?");
                args.add(String.valueOf(filter == FILTER_DELETED ? ACTION_DELETED
                        : filter == FILTER_EDITED ? ACTION_EDITED : ACTION_SAVED));
            }
            if (messageId != 0) {
                if (where.length() > 0) where.append(" AND ");
                where.append("message_id = ?");
                args.add(String.valueOf(messageId));
            }
            boolean unicode = false;
            if (!TextUtils.isEmpty(query)) {
                unicode = PengramSmartSearch.requiresSmartArchiveScan(query);
                for (int i = 0; i < query.length(); i++) {
                    if (query.charAt(i) > 127) { unicode = true; break; }
                }
                if (!unicode) {
                    if (where.length() > 0) where.append(" AND ");
                    where.append("(text LIKE ? ESCAPE '\\' OR prev_text LIKE ? ESCAPE '\\')");
                    String escaped = query.replace("\\", "\\\\").replace("%", "\\%")
                            .replace("_", "\\_");
                    args.add("%" + escaped + "%");
                    args.add("%" + escaped + "%");
                }
            }
            // Select the newest matching snapshots first. A simple ascending LIMIT used to
            // discard recent deletions as soon as the history exceeded one page.
            String order = messageId != 0 ? "saved_at DESC, id DESC"
                    : "date DESC, message_id DESC, saved_at DESC, id DESC";
            String sql = "SELECT id, account, dialog_id, message_id, from_id, date, saved_at, action, text, prev_text, out, data, prev_data, prev_media_path FROM " + TABLE +
                    (where.length() > 0 ? (" WHERE " + where) : "") +
                    " ORDER BY " + order + (unicode ? "" : " LIMIT " + Math.max(1, limit));
            c = history.getReadableDatabase().rawQuery(sql, args.toArray(new String[0]));
            String needle = unicode ? query.toLowerCase(Locale.ROOT) : null;
            while (c.moveToNext() && result.size() < Math.max(1, limit)) {
                // SQLite LIKE case-folds ASCII only. Filter other scripts in Java on this
                // background reader; apply the page limit to matches, not database rows.
                final long rowFromId = c.getLong(4);
                if (unicode && !(c.getString(8) != null && c.getString(8).toLowerCase(Locale.ROOT).contains(needle))
                        && !(c.getString(9) != null && c.getString(9).toLowerCase(Locale.ROOT).contains(needle))
                        && !PengramSmartSearch.matchesArchiveText(c.getString(8), c.getString(9),
                                resolveCachedPeerName(account, rowFromId != 0 ? rowFromId : c.getLong(2)), query)) {
                    continue;
                }
                Entry e = new Entry();
                e.rowId = c.getLong(0);
                e.account = c.getInt(1);
                e.dialogId = c.getLong(2);
                e.messageId = c.getInt(3);
                e.fromId = c.getLong(4);
                e.date = c.getInt(5);
                e.savedAt = c.getInt(6);
                e.action = c.getInt(7);
                e.text = c.getString(8);
                e.prevText = c.getString(9);
                e.out = c.getInt(10) != 0;
                try {
                    e.data = c.getBlob(11);
                } catch (Throwable ignore) {
                    e.data = null;
                }
                e.prevData = c.getBlob(12);
                e.prevMediaPath = c.getString(13);
                result.add(e);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        if (ascending) {
            java.util.Collections.reverse(result);
        }
        return result;
    }

    /** сколько раз правили конкретное сообщение */
    public static int getEditCount(long dialogId, int messageId) {
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery(
                    "SELECT COUNT(*) FROM " + TABLE + " WHERE dialog_id = ? AND message_id = ? AND action = " + ACTION_EDITED,
                    new String[]{String.valueOf(dialogId), String.valueOf(messageId)});
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return 0;
    }

    public static int getCountForAccount(int account, long dialogId) {
        return getCountForAccount(account, dialogId, false);
    }

    public static int getCountForAccount(int account, long dialogId, boolean changesOnly) {
        if (account < 0 && dialogId != 0) return 0;
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        Cursor c = null;
        try {
            String where = "";
            final ArrayList<String> args = new ArrayList<>();
            if (account >= 0) {
                where = "account = ?";
                args.add(String.valueOf(account));
            }
            if (dialogId != 0) {
                where += where.isEmpty() ? "dialog_id = ?" : " AND dialog_id = ?";
                args.add(String.valueOf(dialogId));
            }
            if (changesOnly) {
                where += where.isEmpty() ? "action IN (?, ?)" : " AND action IN (?, ?)";
                args.add(String.valueOf(ACTION_DELETED));
                args.add(String.valueOf(ACTION_EDITED));
            }
            c = history.getReadableDatabase().rawQuery(
                    "SELECT COUNT(*) FROM " + TABLE + (where.isEmpty() ? "" : " WHERE " + where),
                    args.toArray(new String[0]));
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Throwable e) {
            FileLog.e(e);
            return 0;
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
    }

    public static int getCount(long dialogId) {
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        Cursor c = null;
        try {
            if (dialogId != 0) return getCountForAccount(UserConfig.selectedAccount, dialogId);
            c = history.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + TABLE, null);
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return 0;
    }

    /** сколько сохранено записей нужного типа (ACTION_DELETED / ACTION_EDITED) */
    public static int getCount(long dialogId, int action) {
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        Cursor c = null;
        try {
            if (dialogId != 0) {
                c = history.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND action = ?",
                        new String[]{String.valueOf(UserConfig.selectedAccount), String.valueOf(dialogId), String.valueOf(action)});
            } else {
                c = history.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + TABLE + " WHERE action = ?",
                        new String[]{String.valueOf(action)});
            }
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return 0;
    }

    /** Глобальное обслуживание после глобального лимита; не выборка чужого чата в UI. */
    private static void reconcilePrunedMarks(SQLiteDatabase db) {
        db.execSQL("DELETE FROM deleted_marks WHERE NOT EXISTS (SELECT 1 FROM history h"
                + " WHERE h.account=deleted_marks.account AND h.dialog_id=deleted_marks.dialog_id"
                + " AND h.message_id=deleted_marks.message_id AND h.action=0)");
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) forgetCommittedMarks(account, 0);
        notifyChanged();
    }

    /** сколько файлов лежит в сохранённых медиа */
    public static int getSavedMediaCount() {
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM saved_media", null);
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return 0;
    }

    // ------------------------------------------------------------------ очистка

    /** удаляет записи старше указанного числа дней; 0 — ничего не трогаем */
    public static int deleteOlderThan(final int days) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            executor.execute(() -> deleteOlderThan(days));
            return 0;
        }
        if (days <= 0) {
            return 0;
        }
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        final int edge = (int) (System.currentTimeMillis() / 1000L) - days * 86400;
        int removed = 0;
        try {
            // Строки удалённых с живой меткой не режем по возрасту (см. enforceEntryLimit)
            removed = history.getWritableDatabase().delete(TABLE,
                    "saved_at > 0 AND saved_at < ?"
                            + " AND NOT (action = 0 AND EXISTS (SELECT 1 FROM " + TABLE_MARKS + " m"
                            + " WHERE m.account = " + TABLE + ".account AND m.dialog_id = " + TABLE + ".dialog_id"
                            + " AND m.message_id = " + TABLE + ".message_id))",
                    new String[]{String.valueOf(edge)});
            invalidateCounts(0);
            if (removed > 0) reconcilePrunedMarks(history.getWritableDatabase());
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return removed;
    }

    /** фоновая автоочистка: сначала по сроку хранения, потом по числу записей */
    public static void autoCleanup() {
        final int days = PengramConfig.getHistoryKeepDays();
        executor.execute(() -> {
            if (days > 0) {
                final int removed = deleteOlderThan(days);
                if (BuildVars.LOGS_ENABLED && removed > 0) {
                    FileLog.d("pengram: автоочистка истории — удалено " + removed + " записей старше " + days + " дней");
                }
            }
            enforceEntryLimit();
            enforceMediaLimit();
        });
    }

    // ------------------------------------------------- уплотнение файла базы

    /** после обновления схемы в базе лежат несжатые записи — их нужно ужать один раз */
    private static volatile boolean pendingCompaction;
    /** VACUUM — дорогая операция, чаще раза в сутки она не нужна */
    private static final long VACUUM_INTERVAL = 24 * 60 * 60 * 1000L;
    private static long lastVacuum;

    /**
     * Разовое уплотнение после обновления.
     *
     * Ничего не выбрасываем: старые записи читаются, ужимаются и кладутся
     * обратно. Делается пачками в фоновом потоке, чтобы не держать базу
     * заблокированной надолго, а в конце — VACUUM: без него SQLite оставляет
     * освободившиеся страницы внутри файла, и «похудевшая» база на диске
     * занимает столько же, сколько занимала.
     */
    public static void compactIfNeeded() {
        final PengramHistory history = getInstance();
        if (history == null) {
            return;
        }
        executor.execute(() -> {
            try {
                history.getWritableDatabase();   // поднимаем базу: onUpgrade выставит флаг
            } catch (Throwable e) {
                FileLog.e(e);
                return;
            }
            if (!pendingCompaction) {
                return;
            }
            final long before = getDatabaseSize();
            int packed = 0;
            boolean completed = false;
            try {
                final SQLiteDatabase db = history.getWritableDatabase();
                while (true) {
                    final ArrayList<long[]> ids = new ArrayList<>();
                    final ArrayList<byte[]> blobs = new ArrayList<>();
                    Cursor c = null;
                    try {
                        c = db.rawQuery("SELECT id, data FROM " + TABLE
                                + " WHERE data IS NOT NULL AND id > ? ORDER BY id LIMIT 200",
                                new String[]{String.valueOf(compactCursor)});
                        while (c.moveToNext()) {
                            ids.add(new long[]{c.getLong(0)});
                            blobs.add(c.getBlob(1));
                        }
                    } finally {
                        if (c != null) {
                            try { c.close(); } catch (Throwable ignore) {}
                        }
                    }
                    if (ids.isEmpty()) {
                        break;
                    }
                    db.beginTransaction();
                    try {
                        for (int a = 0; a < ids.size(); a++) {
                            final long rowId = ids.get(a)[0];
                            compactCursor = rowId;
                            final byte[] raw = blobs.get(a);
                            if (raw == null || isPacked(raw)) {
                                continue;
                            }
                            final byte[] small = pack(raw);
                            if (small == raw || small.length >= raw.length) {
                                continue;
                            }
                            final ContentValues cv = new ContentValues();
                            cv.put("data", small);
                            db.update(TABLE, cv, "id = ?", new String[]{String.valueOf(rowId)});
                            packed++;
                        }
                        db.setTransactionSuccessful();
                    } finally {
                        db.endTransaction();
                    }
                }
                completed = true;
            } catch (Throwable e) {
                FileLog.e(e);
            }
            // Флаг сбрасываем только после успешного завершения пачек: если
            // уплотнение оборвалось, следующий вызов повторит работу
            // (курсор compactCursor уже продвинут по обработанным записям).
            if (completed) {
                pendingCompaction = false;
            }
            vacuum(true);
            statsDirty = true;
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("pengram: журнал уплотнён, сжато записей " + packed
                        + ", файл " + before + " → " + getDatabaseSize());
            }
        });
    }

    /** id последней обработанной записи — чтобы пачки не пересекались */
    private static volatile long compactCursor;

    /** вернуть файлу базы освободившиеся страницы */
    static void vacuum(boolean force) {
        final PengramHistory history = getInstance();
        if (history == null) {
            return;
        }
        final long now = System.currentTimeMillis();
        // force пропускает только проверку интервала: место на диске и батарею
        // проверяем всегда — VACUUM на почти полном диске или почти пустой
        // батарее вреден даже по явному запросу.
        if (!force && now - lastVacuum < VACUUM_INTERVAL) return;
        try {
            final File database = ApplicationLoader.applicationContext.getDatabasePath(DB_NAME);
            if (database.getUsableSpace() < Math.max(32L * 1024 * 1024, database.length() * 2)) return;
            final android.content.Intent battery = ApplicationLoader.applicationContext.registerReceiver(null,
                    new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0 && level * 100 / scale < 15
                        && battery.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) == 0) return;
            }
            lastVacuum = now;
            history.getWritableDatabase().execSQL("VACUUM");
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** сколько записей журнала осталось после прошлой проверки — чтобы не считать на каждое сохранение */
    private static volatile int entriesSinceCheck;

    /**
     * Потолок по числу записей: журнал ведёт себя как кольцевой буфер —
     * когда записей больше лимита, самые старые уходят. Иначе база растёт вечно.
     */
    public static void enforceEntryLimit() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            executor.execute(PengramHistory::enforceEntryLimit);
            return;
        }
        final int limit = PengramConfig.getHistoryMaxEntries();
        if (limit <= 0) {
            return;
        }
        final PengramHistory history = getInstance();
        if (history == null) return;
        try {
            final int total = getCount(0);
            if (total <= limit) {
                return;
            }
            // оставляем ровно limit самых свежих записей; строки удалённых
            // сообщений с живой меткой не трогаем — без снимка призрак в базе
            // Telegram «оживёт» обычным сообщением
            final int removed = history.getWritableDatabase().delete(TABLE,
                    "id NOT IN (SELECT id FROM " + TABLE + " ORDER BY id DESC LIMIT " + limit + ")"
                            + " AND NOT (action = 0 AND EXISTS (SELECT 1 FROM " + TABLE_MARKS + " m"
                            + " WHERE m.account = " + TABLE + ".account AND m.dialog_id = " + TABLE + ".dialog_id"
                            + " AND m.message_id = " + TABLE + ".message_id))", null);
            invalidateCounts(0);
            statsDirty = true;
            if (removed > 0) {
                reconcilePrunedMarks(history.getWritableDatabase());
                vacuum(false);
            }
            if (BuildVars.LOGS_ENABLED && removed > 0) {
                FileLog.d("pengram: журнал подрезан до " + limit + " записей, удалено " + removed);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** вызывается после сохранения: раз в сотню записей проверяем, не пора ли подрезать */
    private static void maybeEnforceLimits() {
        if (++entriesSinceCheck < 100) {
            return;
        }
        entriesSinceCheck = 0;
        executor.execute(() -> {
            enforceEntryLimit();
            final int days = PengramConfig.getHistoryKeepDays();
            if (days > 0) {
                deleteOlderThan(days);
            }
        });
    }

    public static void clear(final int account, final long dialogId) {
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                SQLiteDatabase db = history.getWritableDatabase();
                final String where = dialogId == 0 ? "account = ?" : "account = ? AND dialog_id = ?";
                final String[] args = dialogId == 0 ? new String[]{String.valueOf(account)}
                        : new String[]{String.valueOf(account), String.valueOf(dialogId)};
                final java.util.HashSet<String> files = collectMediaPaths(db, where, args);
                final ArrayList<long[]> ghostPairs = collectDeletedPairs(db,
                        "SELECT dialog_id, message_id FROM " + TABLE + " WHERE " + where + " AND action = " + ACTION_DELETED, args);
                db.beginTransaction();
                try {
                    if (dialogId == 0) {
                        db.delete(TABLE, "account = ?", new String[]{String.valueOf(account)});
                    } else {
                        db.delete(TABLE, "account = ? AND dialog_id = ?", new String[]{String.valueOf(account), String.valueOf(dialogId)});
                    }
                    db.delete(TABLE_MARKS, where, args);
                    db.delete(TABLE_BURNED, where, args);
                    db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
                forgetCommittedMarks(account, dialogId);
                cascadeDeleteGhosts(account, ghostPairs);
                cleanupUnreferencedMedia(db, files);
                invalidateCounts(dialogId);
                notifyChanged();
            } catch (Throwable e) { FileLog.e(e); }
        });
    }

    public static void deleteEntry(final int account, final long rowId) {
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                SQLiteDatabase db = history.getWritableDatabase();
                final String[] args = {String.valueOf(account), String.valueOf(rowId)};
                final java.util.HashSet<String> files = collectMediaPaths(db, "account = ? AND id = ?", args);
                final ArrayList<long[]> ghostPairs = collectDeletedPairs(db,
                        "SELECT dialog_id, message_id FROM " + TABLE + " WHERE account = ? AND id = ? AND action = " + ACTION_DELETED, args);
                db.beginTransaction();
                try {
                    db.delete(TABLE, "account = ? AND id = ?", args);
                    // Только запись ACTION_DELETED даёт право на метку, не история правок.
                    db.execSQL("DELETE FROM deleted_marks WHERE account = ? AND NOT EXISTS"
                            + " (SELECT 1 FROM history h WHERE h.account=deleted_marks.account"
                            + " AND h.dialog_id=deleted_marks.dialog_id AND h.message_id=deleted_marks.message_id AND h.action=0)",
                            new Object[]{account});
                    db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
                forgetCommittedMarks(account, 0);
                cascadeDeleteGhosts(account, ghostPairs);
                cleanupUnreferencedMedia(db, files);
                invalidateCounts(0);
                notifyChanged();
            } catch (Throwable e) { FileLog.e(e); }
        });
    }

    private static ArrayList<long[]> collectDeletedPairs(SQLiteDatabase db, String query, String[] args) {
        final ArrayList<long[]> pairs = new ArrayList<>();
        Cursor c = null;
        try {
            c = db.rawQuery(query, args);
            while (c.moveToNext()) {
                pairs.add(new long[]{c.getLong(0), c.getLong(1)});
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return pairs;
    }

    /**
     * Pengram: строки удалённых сообщений, чьи снимки и метки только что
     * вычищены из архива, обязаны исчезнуть и из базы Telegram. Иначе
     * призрак, потерявший метку, «оживёт» обычным сообщением со всеми
     * обычными действиями. Guard user-deleted запрещает стоковым хукам
     * повторно снимать эти сообщения; cacheOnly — без серверного запроса
     * (сервер их уже удалил).
     */
    private static void cascadeDeleteGhosts(final int account, final ArrayList<long[]> pairs) {
        if (pairs == null || pairs.isEmpty()) {
            return;
        }
        try {
            final java.util.HashMap<Long, ArrayList<Integer>> byDialog = new java.util.HashMap<>();
            for (long[] p : pairs) {
                if (p == null || p.length < 2 || p[0] == 0 || DialogObject.isEncryptedDialog(p[0]) || !isRealId((int) p[1])) {
                    continue;
                }
                ArrayList<Integer> ids = byDialog.get(p[0]);
                if (ids == null) {
                    ids = new ArrayList<>();
                    byDialog.put(p[0], ids);
                }
                ids.add((int) p[1]);
            }
            if (byDialog.isEmpty()) {
                return;
            }
            for (java.util.Map.Entry<Long, ArrayList<Integer>> e : byDialog.entrySet()) {
                guardUserDeleted(account, e.getKey(), e.getValue());
            }
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    MessagesController controller = MessagesController.getInstance(account);
                    for (java.util.Map.Entry<Long, ArrayList<Integer>> e : byDialog.entrySet()) {
                        controller.deleteMessages(e.getValue(), null, null, e.getKey(), 0, false, 0, true);
                    }
                } catch (Throwable ex) {
                    FileLog.e(ex);
                }
            });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void forgetCommittedMarks(int account, long dialogId) {
        marksCacheGeneration.incrementAndGet();
        final ArrayList<Long> reload = new ArrayList<>();
        synchronized (marksCache) {
            if (dialogId == 0) {
                android.util.LongSparseArray<java.util.Set<Integer>> old = accountMarks(account);
                for (int i = 0; i < old.size(); i++) reload.add(old.keyAt(i));
                marksCache.remove(account);
                forgetLoadedMarks(account);
            } else {
                reload.add(dialogId);
                accountMarks(account).remove(dialogId);
                fastMarksByDialog.remove(marksKey(account, dialogId));
                marksLoadedDialogs.remove(marksKey(account, dialogId));
            }
        }
        synchronized (burnedCache) {
            if (dialogId == 0) {
                android.util.LongSparseArray<java.util.Set<Integer>> oldBurned = accountBurnedMarks(account);
                for (int i = 0; i < oldBurned.size(); i++) {
                    if (!reload.contains(oldBurned.keyAt(i))) reload.add(oldBurned.keyAt(i));
                }
                burnedCache.remove(account);
                forgetLoadedBurned(account);
            } else {
                if (!reload.contains(dialogId)) reload.add(dialogId);
                accountBurnedMarks(account).remove(dialogId);
                fastBurnedByDialog.remove(marksKey(account, dialogId));
                burnedLoadedDialogs.remove(marksKey(account, dialogId));
            }
        }
        for (Long did : reload) {
            loadMarks(account, did, null);
            loadBurnedMarks(account, did, null);
        }
    }

    private static java.util.HashSet<String> collectMediaPaths(SQLiteDatabase db, String where, String[] args) {
        final java.util.HashSet<String> paths = new java.util.HashSet<>();
        try (Cursor c = db.rawQuery("SELECT account, data, prev_data, prev_media_path FROM history WHERE " + where, args)) {
            while (c.moveToNext()) {
                if (!c.isNull(3)) paths.add(c.getString(3));
                for (int col = 1; col <= 2; col++) {
                    final byte[] blob = c.getBlob(col);
                    TLRPC.Message message = deserialize(blob, c.getInt(0));
                    if (blob != null && message == null) paths.add(""); // Нельзя доказать отсутствие ссылки.
                    if (message != null && !TextUtils.isEmpty(message.attachPath)) paths.add(message.attachPath);
                }
            }
        }
        return paths;
    }

    /** Файлы могут разделяться ревизиями и аккаунтами: глобальная проверка владения намеренна. */
    private static void cleanupUnreferencedMedia(SQLiteDatabase db, java.util.HashSet<String> candidates) {
        try { cleanupUnreferencedMediaInternal(db, candidates); }
        catch (Throwable e) { FileLog.e(e); }
    }

    private static void cleanupUnreferencedMediaInternal(SQLiteDatabase db, java.util.HashSet<String> candidates) {
        if (candidates.isEmpty()) return;
        final java.util.HashSet<String> live = collectMediaPaths(db, "1=1", null);
        if (live.contains("")) return; // При повреждённом снимке не рискуем удалить ещё нужный файл.
        candidates.removeAll(live);
        final File directory = privateMediaDir();
        if (directory == null) return;
        for (String path : candidates) {
            try {
                final File file = new File(path);
                // Не удаляем исходный Telegram cache, чужой путь или явно экспортированную галерею.
                if (!file.getCanonicalPath().startsWith(directory.getCanonicalPath() + File.separator)) continue;
                if (!file.exists() || file.delete()) {
                    db.delete("saved_media", "path = ?", new String[]{path});
                }
            } catch (Throwable e) { FileLog.e(e); }
        }
    }

    public static long getDatabaseSize() {
        try {
            if (ApplicationLoader.applicationContext == null) return 0;
            File f = ApplicationLoader.applicationContext.getDatabasePath(DB_NAME);
            if (f == null) return 0;
            return f.length() + new File(f.getPath() + "-wal").length() + new File(f.getPath() + "-shm").length();
        } catch (Throwable e) {
            return 0;
        }
    }

    // ------------------------------------------------- последний онлайн / прочтение

    public static void saveLastOnline(final int account, final long userId, final int unixtime) {
        if (userId == 0 || unixtime <= 0) return;
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                SQLiteDatabase db = history.getWritableDatabase();
                db.execSQL("INSERT OR IGNORE INTO peer_meta_account (account, peer_id, last_online, read_date) VALUES (?, ?, 0, 0)", new Object[]{account, userId});
                db.execSQL("UPDATE peer_meta_account SET last_online = MAX(last_online, ?) WHERE account = ? AND peer_id = ?", new Object[]{unixtime, account, userId});
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public static void saveReadDate(final int account, final long peerId, final int unixtime) {
        if (peerId == 0 || unixtime <= 0) return;
        final PengramHistory history = getInstance();
        if (history == null) return;
        executor.execute(() -> {
            try {
                SQLiteDatabase db = history.getWritableDatabase();
                db.execSQL("INSERT OR IGNORE INTO peer_meta_account (account, peer_id, last_online, read_date) VALUES (?, ?, 0, 0)", new Object[]{account, peerId});
                db.execSQL("UPDATE peer_meta_account SET read_date = MAX(read_date, ?) WHERE account = ? AND peer_id = ?", new Object[]{unixtime, account, peerId});
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** @return {last_online, read_date} */
    public static int[] getPeerMeta(int account, long peerId) {
        final int[] result = new int[]{0, 0};
        final PengramHistory history = getInstance();
        if (history == null || peerId == 0) return result;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery("SELECT last_online, read_date FROM peer_meta_account WHERE account = ? AND peer_id = ?",
                    new String[]{String.valueOf(account), String.valueOf(peerId)});
            if (c.moveToFirst()) {
                result[0] = c.getInt(0);
                result[1] = c.getInt(1);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return result;
    }

    public static boolean isPhotoOrVideo(TLRPC.Message message) {
        if (message == null || message.media == null) return false;
        if (message.media.photo != null) return true;
        TLRPC.Document document = message.media.document;
        if (document == null) return false;
        if (document.mime_type != null && document.mime_type.startsWith("video/")) return true;
        if (document.attributes == null) return false;
        for (TLRPC.DocumentAttribute attribute : document.attributes) {
            if (attribute instanceof TLRPC.TL_documentAttributeVideo) return true;
        }
        return false;
    }

    public static boolean isEditedPhotoOrVideo(TLRPC.Message previous, TLRPC.Message current) {
        if (previous == null || current == null || !isPhotoOrVideo(previous)) return false;
        boolean oldPhoto = previous.media.photo != null;
        boolean newPhoto = current.media != null && current.media.photo != null;
        if (oldPhoto != newPhoto) return true;
        long oldId = oldPhoto ? previous.media.photo.id : previous.media.document.id;
        long newId = current.media == null ? 0 : newPhoto ? current.media.photo.id
                : current.media.document != null ? current.media.document.id : 0;
        return oldId != newId;
    }

    private static String preserveEditedMedia(int account, long dialogId, TLRPC.Message previous) {
        try {
            if (!isPhotoOrVideo(previous)) return null;
            File source = FileLoader.getInstance(account).getPathToMessage(previous);
            if ((source == null || !source.isFile()) && !TextUtils.isEmpty(previous.attachPath)) {
                source = new File(previous.attachPath);
            }
            if (source == null || !source.isFile() || source.length() == 0) return null;
            boolean photo = previous.media.photo != null;
            String filename = "edited_" + account + "_" + dialogId + "_" + previous.id
                    + "_" + System.nanoTime() + (photo ? ".jpg" : ".mp4");
            File saved = savePrivateCopy(source, filename, PengramConfig.getMediaFolder());
            if (saved != null) {
                previous.attachPath = saved.getAbsolutePath();
                trackSavedMedia(null, saved.getAbsolutePath(), saved.length());
                return saved.getAbsolutePath();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    // --------------------------------------------- сохранение медиа удалёнок

    /**
     * Копирует вложение удалённого сообщения в общую папку /storage/emulated/0/<folder>.
     * Download остаётся только для файлов, которые явно скачал сам пользователь. Голосовые
     * сообщения намеренно не экспортируются: они остаются частью приватной истории Pengram.
     */
    public static void saveMediaCopy(final File source, final String displayName, final String mimeType,
                                     final boolean isVideo, final boolean isImage) {
        if (source == null || !source.exists() || ApplicationLoader.applicationContext == null) {
            return;
        }
        executor.execute(() -> {
            try {
                if (!PengramConfig.isMediaToGallery()) {
                    // по умолчанию копии живут внутри Pengram: ни галерея, ни другие
                    // программы их не видят (в папке лежит .nomedia)
                    final File dest = savePrivateCopy(source, displayName, PengramConfig.getMediaFolder());
                    if (dest != null) {
                        trackSavedMedia(null, dest.getAbsolutePath(), dest.length());
                    }
                    return;
                }
                final String folder = PengramConfig.getMediaFolder();
                final String mime = mimeType != null ? mimeType : (isVideo ? "video/mp4" : isImage ? "image/jpeg" : "application/octet-stream");
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    final Uri collection = MediaStore.Files.getContentUri("external");
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, folder + "/");
                    Uri uri = ApplicationLoader.applicationContext.getContentResolver().insert(collection, cv);
                    if (uri == null) {
                        return;
                    }
                    try (FileInputStream in = new FileInputStream(source);
                         OutputStream out = ApplicationLoader.applicationContext.getContentResolver().openOutputStream(uri)) {
                        if (out == null) return;
                        byte[] buf = new byte[64 * 1024];
                        int len;
                        while ((len = in.read(buf)) > 0) {
                            out.write(buf, 0, len);
                        }
                    }
                    trackSavedMedia(uri.toString(), null, source.length());
                } else {
                    File dir = new File(Environment.getExternalStorageDirectory(), folder);
                    if (!dir.exists() && !dir.mkdirs()) {
                        return;
                    }
                    File dest = new File(dir, displayName);
                    try (FileInputStream in = new FileInputStream(source);
                         FileOutputStream out = new FileOutputStream(dest)) {
                        byte[] buf = new byte[64 * 1024];
                        int len;
                        while ((len = in.read(buf)) > 0) {
                            out.write(buf, 0, len);
                        }
                    }
                    trackSavedMedia(null, dest.getAbsolutePath(), dest.length());
                    try {
                        android.media.MediaScannerConnection.scanFile(ApplicationLoader.applicationContext,
                                new String[]{dest.getAbsolutePath()}, new String[]{mime}, null);
                    } catch (Throwable ignore) {}
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** папка внутри приложения: её не видит ни галерея, ни другие программы */
    public static File privateMediaDir() {
        try {
            File base = ApplicationLoader.applicationContext.getExternalFilesDir(null);
            if (base == null) {
                base = ApplicationLoader.applicationContext.getFilesDir();
            }
            if (base == null) {
                return null;
            }
            final File dir = new File(base, PengramConfig.getMediaFolder());
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            final File noMedia = new File(dir, ".nomedia");
            if (!noMedia.exists()) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    noMedia.createNewFile();
                } catch (Throwable ignore) {
                }
            }
            return dir;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Сохраняет голосовое во внутреннем каталоге приложения. Оно остаётся доступно
     * истории Pengram, но не появляется в /storage/emulated/0/Pengram и медиатеке.
     * Метод синхронный: вызывающий код успевает записать новый attachPath в историю.
     */
    public static File savePrivateVoiceCopy(File source, String displayName) {
        if (source == null || !source.exists()) return null;
        final File dest = savePrivateCopy(source, displayName, PengramConfig.getMediaFolder());
        if (dest != null) {
            trackSavedMedia(null, dest.getAbsolutePath(), dest.length());
        }
        return dest;
    }

    private static File savePrivateCopy(File source, String displayName, String folder) {
        final File dir = privateMediaDir();
        if (dir == null) {
            return null;
        }
        String name = displayName == null || displayName.isEmpty() ? ("media_" + System.currentTimeMillis()) : displayName;
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        File dest = new File(dir, name);
        int index = 1;
        while (dest.exists() && index < 1000) {
            final int dot = name.lastIndexOf('.');
            final String base = dot > 0 ? name.substring(0, dot) : name;
            final String ext = dot > 0 ? name.substring(dot) : "";
            dest = new File(dir, base + "_" + index + ext);
            index++;
        }
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest)) {
            final byte[] buffer = new byte[64 * 1024];
            int length;
            while ((length = in.read(buffer)) > 0) {
                out.write(buffer, 0, length);
            }
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
        return dest;
    }

    // ------------------------------------------------- приватные копии медиа по именам вложения

    /**
     * Каталог приватных копий медиа, названных так же, как кэш-файлы FileLoader
     * (getAttachFileName). Копии живут на файлах приложения: переживают чистку
     * кэша Telegram и то, что сервер удалённое/одноразовое уже не отдаст.
     * FileLoader подставляет их по имени файла, когда штатного файла нет.
     */
    public static File savedMediaDir(int account) {
        try {
            if (ApplicationLoader.applicationContext == null) {
                return null;
            }
            final File dir = new File(ApplicationLoader.getFilesDirFixed(), "pengram_saved" + File.separator + account);
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            return dir;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static final java.util.HashMap<Integer, java.util.HashSet<String>> savedAttachNames = new java.util.HashMap<>();

    private static java.util.HashSet<String> loadSavedAttachNames(int account) {
        synchronized (savedAttachNames) {
            java.util.HashSet<String> names = savedAttachNames.get(account);
            if (names == null) {
                names = new java.util.HashSet<>();
                final File dir = savedMediaDir(account);
                if (dir != null) {
                    final File[] files = dir.listFiles();
                    if (files != null) {
                        for (File f : files) {
                            names.add(f.getName());
                        }
                    }
                }
                savedAttachNames.put(account, names);
            }
            return names;
        }
    }

    private static void registerSavedAttachName(int account, String name) {
        if (name == null || name.isEmpty()) {
            return;
        }
        synchronized (savedAttachNames) {
            loadSavedAttachNames(account).add(name);
        }
    }

    /** Файл приватной копии по имени вложения — или null, если такой нет. */
    public static File getSavedAttachFile(int account, String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return null;
        }
        synchronized (savedAttachNames) {
            if (!loadSavedAttachNames(account).contains(fileName)) {
                return null;
            }
        }
        final File dir = savedMediaDir(account);
        if (dir == null) {
            return null;
        }
        final File f = new File(dir, fileName);
        return f.exists() && f.length() > 0 ? f : null;
    }

    /** Путь принадлежит нашему каталогу приватных копий? */
    public static boolean isSavedMediaPath(String path) {
        return path != null && path.contains("pengram_saved");
    }

    /** Имя вложения, под которым FileLoader ищет файл этого сообщения (главный размер). */
    private static String mainAttachName(TLRPC.Message message) {
        try {
            final TLRPC.MessageMedia media = message != null ? message.media : null;
            if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo != null) {
                String main = null;
                int bestSize = -1;
                for (TLRPC.PhotoSize size : media.photo.sizes) {
                    if (size.location == null || size instanceof TLRPC.TL_photoStrippedSize || size instanceof TLRPC.TL_photoPathSize) {
                        continue;
                    }
                    final String name = FileLoader.getAttachFileName(size);
                    if (!TextUtils.isEmpty(name) && size.size > bestSize) {
                        bestSize = size.size;
                        main = name;
                    }
                }
                return main;
            } else if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
                return FileLoader.getAttachFileName(media.document);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    /** Путь приватной копии медиа сообщения (главный размер) или null, если копии нет. */
    public static String getSavedAttachPath(int account, TLRPC.Message message) {
        final String name = mainAttachName(message);
        if (name == null) {
            return null;
        }
        final File f = getSavedAttachFile(account, name);
        return f != null ? f.getAbsolutePath() : null;
    }

    /**
     * Копирует файл в приватный каталог под всеми именами вложения сообщения
     * (у фото — все размеры hardlink'ами на один файл). Идемпотентно: копия
     * другого размера (недокачанное видео при первом preserve) перезаписывается.
     * Возвращает путь главной копии или null.
     */
    public static String preserveSavedMediaCopy(int account, TLRPC.Message message, File source) {
        File tempPlain = null;
        try {
            if (message == null || source == null) {
                return null;
            }
            // Одноразовые медиа Telegram хранит только зашифрованными (.enc в кэше).
            // Раньше шифрованные байты копировались под обычным именем вложения:
            // призрак, просмотр и пересылка такой копии были битыми. Теперь источник
            // сначала расшифровывается во временный чистый файл — в приватное
            // хранилище всегда попадает обычный файл. Если ключа нет, остаёмся
            // с сырой копией (пересылка всё равно попробует расшифровать её на лету).
            File effectiveSource = source;
            final boolean sourcePlain = source.exists() && source.length() > 0
                    && !source.getName().endsWith(".enc");
            if (!sourcePlain) {
                final File enc = source.getName().endsWith(".enc")
                        ? source : new File(source.getPath() + ".enc");
                if (enc.exists() && enc.length() > 0) {
                    final File dir0 = savedMediaDir(account);
                    if (dir0 != null) {
                        tempPlain = File.createTempFile("dec_", ".dat", dir0);
                        if (PengramCopySender.decryptSecretFile(enc, tempPlain) && tempPlain.length() > 0) {
                            effectiveSource = tempPlain;
                        } else {
                            tempPlain.delete();
                            tempPlain = null;
                            effectiveSource = enc;
                        }
                    }
                }
            }
            if (effectiveSource == null || !effectiveSource.exists() || effectiveSource.length() <= 0) {
                return null;
            }
            final File copySource = effectiveSource;
            final TLRPC.MessageMedia media = message.media;
            final ArrayList<String> names = new ArrayList<>();
            if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo != null) {
                for (TLRPC.PhotoSize size : media.photo.sizes) {
                    if (size.location == null || size instanceof TLRPC.TL_photoStrippedSize || size instanceof TLRPC.TL_photoPathSize) {
                        continue;
                    }
                    final String name = FileLoader.getAttachFileName(size);
                    if (!TextUtils.isEmpty(name) && !names.contains(name)) {
                        names.add(name);
                    }
                }
            } else if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
                final String name = FileLoader.getAttachFileName(media.document);
                if (!TextUtils.isEmpty(name)) {
                    names.add(name);
                }
            }
            if (names.isEmpty()) {
                return null;
            }
            final File dir = savedMediaDir(account);
            if (dir == null) {
                return null;
            }
            final long sourceLength = copySource.length();
            for (String name : names) {
                final File dest = new File(dir, name);
                if (dest.exists() && dest.length() == sourceLength) {
                    registerSavedAttachName(account, name);
                    continue;
                }
                if (dest.exists()) {
                    dest.delete();
                }
                boolean linked = false;
                try {
                    java.nio.file.Files.createLink(dest.toPath(), copySource.toPath());
                    linked = true;
                } catch (Throwable ignore) {}
                if (!linked) {
                    try (FileInputStream in = new FileInputStream(copySource);
                         FileOutputStream out = new FileOutputStream(dest)) {
                        final byte[] buffer = new byte[64 * 1024];
                        int length;
                        while ((length = in.read(buffer)) > 0) {
                            out.write(buffer, 0, length);
                        }
                    }
                }
                registerSavedAttachName(account, name);
            }
            final String mainName = mainAttachName(message);
            return mainName != null ? new File(dir, mainName).getAbsolutePath() : null;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (tempPlain != null) {
                //noinspection ResultOfMethodCallIgnored
                tempPlain.delete();
            }
        }
    }

    /** Идёт ли уже упреждающая защита этого once-медиа (антидубль поллинга). */
    private static final java.util.HashSet<String> oncePreserveInFlight = new java.util.HashSet<>();

    /**
     * Упреждающая защита входящего одноразового медиа: файл скачивается сразу
     * при получении и копируется в приватное хранилище, пока отправитель не
     * удалил сообщение. Без этого удалённое до просмотра once-медиа физически
     * не переслать (и не посмотреть): на сервере файла уже нет, а на устройстве
     * его никогда не было. Работает только при включённом «сохранять одноразовые».
     */
    public static void preserveIncomingOnceMediaAsync(final int account, final TLRPC.Message message) {
        try {
            if (message == null || message.media == null || message.media.ttl_seconds == 0
                    || message.out || message.id <= 0) {
                return;
            }
            final long dialogId = MessageObject.getDialogId(message);
            if (dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) {
                return;
            }
            if (getSavedAttachPath(account, message) != null) {
                return;
            }
            final String key = account + ":" + dialogId + ":" + message.id;
            synchronized (oncePreserveInFlight) {
                if (!oncePreserveInFlight.add(key)) {
                    return;
                }
            }
            final byte[] data = serialize(message);
            if (data == null) {
                finishOncePreserve(key);
                return;
            }
            executor.execute(() -> {
                try {
                    final TLRPC.Message copy = deserialize(data, account);
                    if (copy == null || copy.media == null) {
                        finishOncePreserve(key);
                        return;
                    }
                    if (getSavedAttachPath(account, copy) != null) {
                        finishOncePreserve(key);
                        return;
                    }
                    if (copy.attachPath != null && new File(copy.attachPath).exists()) {
                        preserveSavedMediaCopy(account, copy, new File(copy.attachPath));
                        finishOncePreserve(key);
                        return;
                    }
                    final FileLoader loader = FileLoader.getInstance(account);
                    final File cached = loader.getPathToMessage(copy);
                    if (cached != null && cached.exists() && cached.length() > 0) {
                        preserveSavedMediaCopy(account, copy, cached);
                        finishOncePreserve(key);
                        return;
                    }
                    // Триггер загрузки: once-файл кладётся в зашифрованный кэш.
                    final MessageObject messageObject = new MessageObject(account, copy, false, false);
                    final TLRPC.MessageMedia media = copy.media;
                    if (media.document != null) {
                        loader.loadFile(media.document, messageObject, FileLoader.PRIORITY_HIGH, 0);
                    } else if (media.photo != null) {
                        final TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(
                                media.photo.sizes, AndroidUtilities.getPhotoSize());
                        if (size != null) {
                            loader.loadFile(ImageLocation.getForObject(size, media.photo),
                                    messageObject, null, FileLoader.PRIORITY_HIGH, 0);
                        }
                    }
                    final TLRPC.Message pollCopy = copy;
                    final int[] tries = {0};
                    final Runnable[] self = new Runnable[1];
                    self[0] = () -> {
                        try {
                            if (getSavedAttachPath(account, pollCopy) != null) {
                                finishOncePreserve(key);
                                return;
                            }
                            File found = null;
                            final File plain = loader.getPathToMessage(pollCopy);
                            if (plain != null) {
                                final File enc = new File(plain.getAbsolutePath() + ".enc");
                                if (enc.exists() && enc.length() > 0) {
                                    found = enc;
                                } else if (plain.exists() && plain.length() > 0) {
                                    found = plain;
                                }
                            }
                            if (found == null && pollCopy.media != null && pollCopy.media.document != null) {
                                final File typed = loader.getPathToAttach(pollCopy.media.document);
                                if (typed != null && typed.exists() && typed.length() > 0) {
                                    found = typed;
                                }
                            }
                            if (found != null) {
                                preserveSavedMediaCopy(account, pollCopy, found);
                                finishOncePreserve(key);
                                return;
                            }
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                        if (++tries[0] < 60) {
                            // ~2 минуты: обычная докачка once-медиа укладывается
                            // в первые попытки, дальше файл уже не появится.
                            Utilities.globalQueue.postRunnable(self[0], 2000);
                        } else {
                            finishOncePreserve(key);
                        }
                    };
                    Utilities.globalQueue.postRunnable(self[0], 2000);
                } catch (Throwable e) {
                    FileLog.e(e);
                    finishOncePreserve(key);
                }
            });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void finishOncePreserve(String key) {
        synchronized (oncePreserveInFlight) {
            oncePreserveInFlight.remove(key);
        }
    }

    /** Упреждающая приватная копия одноразового медиа (например, исходящего при отправке). */
    public static void preserveOnceMediaAsync(final int account, final TLRPC.Message message) {
        if (message == null || message.media == null || message.media.ttl_seconds == 0) {
            return;
        }
        final byte[] data = serialize(message);
        if (data == null) {
            return;
        }
        executor.execute(() -> {
            try {
                final TLRPC.Message copy = deserialize(data, account);
                if (copy == null) {
                    return;
                }
                File source = null;
                if (!TextUtils.isEmpty(copy.attachPath)) {
                    final File attached = new File(copy.attachPath);
                    if (attached.exists() && attached.length() > 0) {
                        source = attached;
                    }
                }
                if (source == null) {
                    source = FileLoader.getInstance(account).getPathToMessage(copy);
                }
                if (source != null && source.exists() && source.length() > 0) {
                    preserveSavedMediaCopy(account, copy, source);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** учёт сохранённого файла + контроль лимита папки (удаляем самые старые) */
    private static void trackSavedMedia(String uri, String path, long size) {
        final PengramHistory history = getInstance();
        if (history == null) return;
        try {
            ContentValues cv = new ContentValues();
            cv.put("uri", uri);
            cv.put("path", path);
            cv.put("size", size);
            cv.put("saved_at", (int) (System.currentTimeMillis() / 1000L));
            history.getWritableDatabase().insert("saved_media", null, cv);
            statsDirty = true;
        } catch (Throwable e) {
            FileLog.e(e);
            return;
        }
        enforceMediaLimit();
    }

    /** суммарный размер сохранённых медиа, байт */
    public static long getSavedMediaSize() {
        final PengramHistory history = getInstance();
        if (history == null) return 0;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery("SELECT SUM(size) FROM saved_media", null);
            if (c.moveToFirst()) {
                return c.getLong(0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return 0;
    }

    private static void enforceMediaLimit() {
        final int limitMb = PengramConfig.getMediaMaxSizeMb();
        if (limitMb <= 0) {
            return;
        }
        final long limit = limitMb * 1024L * 1024L;
        final PengramHistory history = getInstance();
        if (history == null) return;
        long total = getSavedMediaSize();
        if (total <= limit) {
            return;
        }
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery("SELECT id, uri, path, size FROM saved_media ORDER BY saved_at ASC, id ASC", null);
            while (c.moveToNext() && total > limit) {
                final long id = c.getLong(0);
                final String uri = c.getString(1);
                final String path = c.getString(2);
                final long size = c.getLong(3);
                boolean removed = false;
                try {
                    if (uri != null && ApplicationLoader.applicationContext != null) {
                        removed = ApplicationLoader.applicationContext.getContentResolver().delete(Uri.parse(uri), null, null) > 0;
                    } else if (path != null) {
                        File f = new File(path);
                        removed = !f.exists() || f.delete();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                if (!removed) {
                    // файл удалить не вышло — строку оставляем, иначе он навсегда
                    // выпадет из учёта и лимит папки станет фикцией
                    continue;
                }
                history.getWritableDatabase().delete("saved_media", "id = ?", new String[]{String.valueOf(id)});
                statsDirty = true;
                total -= size;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
    }

    public static void clearSavedMedia() {
        final PengramHistory history = getInstance();
        if (history == null) return;
        Cursor c = null;
        try {
            c = history.getReadableDatabase().rawQuery("SELECT uri, path FROM saved_media", null);
            while (c.moveToNext()) {
                final String uri = c.getString(0);
                final String path = c.getString(1);
                try {
                    if (uri != null && ApplicationLoader.applicationContext != null) {
                        ApplicationLoader.applicationContext.getContentResolver().delete(Uri.parse(uri), null, null);
                    } else if (path != null) {
                        new File(path).delete();
                    }
                } catch (Throwable ignore) {}
            }
            history.getWritableDatabase().delete("saved_media", null, null);
            statsDirty = true;
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
    }

    /** Имя файла по шаблону пользователя */
    public static String buildFileName(String pattern, long dialogId, int messageId, int date, String extension) {
        if (pattern == null || pattern.trim().isEmpty()) {
            pattern = PengramConfig.DEFAULT_MEDIA_PATTERN;
        }
        String chatName;
        try {
            if (dialogId > 0) {
                TLGen_User user = MessagesController.getInstance(UserConfig.selectedAccount).getUser(dialogId);
                chatName = user != null ? UserObject.getUserName(user) : String.valueOf(dialogId);
            } else {
                TLGen_Chat chat = MessagesController.getInstance(UserConfig.selectedAccount).getChat(-dialogId);
                chatName = chat != null ? chat.title : String.valueOf(dialogId);
            }
        } catch (Throwable e) {
            chatName = String.valueOf(dialogId);
        }
        chatName = sanitize(chatName);
        final Date d = new Date((date > 0 ? date : (int) (System.currentTimeMillis() / 1000L)) * 1000L);
        String name = pattern
                .replace("{date}", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d))
                .replace("{time}", new SimpleDateFormat("HH-mm-ss", Locale.US).format(d))
                .replace("{chat}", chatName)
                .replace("{id}", String.valueOf(messageId))
                .replace("{dialog}", String.valueOf(dialogId));
        name = sanitize(name);
        if (name.isEmpty()) {
            name = "pengram_" + messageId;
        }
        if (extension != null && !extension.isEmpty() && !name.toLowerCase(Locale.US).endsWith("." + extension.toLowerCase(Locale.US))) {
            name = name + "." + extension;
        }
        return name;
    }

    private static String sanitize(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\\\/:*?\"<>|\\n\\r]", "_").trim();
    }

    // --------------------------------------------------------------- хелперы

    /** короткое описание медиа, если текста нет */
    public static String describe(TLRPC.Message message) {
        if (message == null) return null;
        if (!TextUtils.isEmpty(message.message)) {
            return message.message;
        }
        if (message.media == null) return null;
        if (message.media instanceof TLRPC.TL_messageMediaPhoto) return "[photo]";
        if (message.media instanceof TLRPC.TL_messageMediaGeo) return "[location]";
        if (message.media instanceof TLRPC.TL_messageMediaContact) return "[contact]";
        if (message.media instanceof TLRPC.TL_messageMediaPoll) return "[poll]";
        if (message.media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.Document doc = message.media.document;
            if (doc != null) {
                for (int i = 0; i < doc.attributes.size(); ++i) {
                    TLRPC.DocumentAttribute a = doc.attributes.get(i);
                    if (a instanceof TLRPC.TL_documentAttributeSticker) return "[sticker]";
                    if (a instanceof TLRPC.TL_documentAttributeAudio) return "[voice/audio]";
                    if (a instanceof TLRPC.TL_documentAttributeVideo) return "[video]";
                }
            }
            return "[file]";
        }
        return "[media]";
    }
}
