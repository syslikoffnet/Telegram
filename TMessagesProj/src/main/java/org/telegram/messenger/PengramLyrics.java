package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Pengram: тексты песен.
 * Текст ищется сам — по исполнителю, названию и длительности трека в открытой базе LRCLIB
 * (там же лежат и караоке-версии с таймкодами). Ничего вводить руками не нужно:
 * один раз найденный текст кладётся в локальный кэш и дальше открывается мгновенно и без сети.
 */
public class PengramLyrics {

    private static final String PREFS = "pengram_lyrics";
    private static final String UA = "Pengram for Android (https://github.com/syslikoffnet/Telegram)";

    /** сколько ждать до следующей попытки, если текст не нашёлся */
    private static final long RETRY_AFTER = 30L * 60 * 1000;

    /**
     * Версия кэша неудачных поисков. Поднимать при любом улучшении поиска или
     * гейтов: иначе треки, помеченные «нет текста» старой логикой, продолжают
     * получать отказ до истечения RETRY_AFTER, и починка подбора до них не
     * доходит. Ключи старых версий просто перестают читаться.
     */
    private static final String FAIL_CACHE_VERSION = "v2";

    public static final int STATE_NONE = 0;
    public static final int STATE_LOADING = 1;
    public static final int STATE_FOUND = 2;
    public static final int STATE_NOT_FOUND = 3;

    public interface Callback {
        void onLyrics(String key, String raw, int state);
    }

    /** кого будить, когда любой поиск текста завершился */
    private static final ArrayList<Runnable> globalListeners = new ArrayList<>();

    public static void addListener(Runnable listener) {
        if (listener != null && !globalListeners.contains(listener)) {
            globalListeners.add(listener);
        }
    }

    public static void removeListener(Runnable listener) {
        globalListeners.remove(listener);
    }

    public static class Line {
        /** время начала строки в миллисекундах, -1 если текст без таймкодов */
        public final long time;
        public final String text;
        /** время начала каждого размеченного слова, мс (enhanced LRC) */
        public final long[] wordTimes;
        /** позиция первого символа соответствующего слова в тексте строки */
        public final int[] wordChars;

        public Line(long time, String text) {
            this(time, text, null, null);
        }

        public Line(long time, String text, long[] wordTimes, int[] wordChars) {
            this.time = time;
            this.text = text;
            this.wordTimes = wordTimes;
            this.wordChars = wordChars;
        }

        public boolean hasWords() {
            return wordTimes != null && wordTimes.length > 1;
        }
    }

    private static final HashMap<String, String> memory = new HashMap<>();
    private static final HashSet<String> loading = new HashSet<>();
    /** кто ещё ждёт этот же текст: ответ придёт всем, а не только первому спросившему */
    private static final HashMap<String, ArrayList<Callback>> waiters = new HashMap<>();

    /** источники опрашиваются одновременно — кто первый, того и текст */
    /** Top-level searches never share workers with the subtasks they wait for. */
    private static final ExecutorService pool = Executors.newFixedThreadPool(2, runnable -> {
        final Thread thread = new Thread(runnable, "PengramLyrics");
        thread.setPriority(Thread.MIN_PRIORITY + 2);
        thread.setDaemon(true);
        return thread;
    });
    private static final ExecutorService sourcePool = Executors.newFixedThreadPool(8, runnable -> {
        final Thread thread = new Thread(runnable, "PengramLyricsSource");
        thread.setPriority(Thread.MIN_PRIORITY + 2);
        thread.setDaemon(true);
        return thread;
    });

    /** общий срок на весь поиск, мс */
    private static final long SEARCH_DEADLINE = 20000;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ ключи

    /** ключ хранения для сообщения с музыкой */
    public static String keyFor(MessageObject messageObject) {
        if (messageObject == null) {
            return null;
        }
        final String artist = artistOf(messageObject);
        final String title = titleOf(messageObject);
        if (TextUtils.isEmpty(title)) {
            return null;
        }
        final String normalizedArtist = TextUtils.isEmpty(artist) ? "" : artist.toLowerCase(Locale.ROOT);
        final String normalizedTitle = title.toLowerCase(Locale.ROOT);
        if (TextUtils.isEmpty(normalizedArtist) || isGenericTitle(title)) {
            final TLRPC.Document document = messageObject.getDocument();
            if (document != null && document.id != 0) {
                // Sparse metadata must not let two unrelated files named "Track 01" share lyrics.
                return "file:" + document.id + "|" + normalizedTitle;
            }
        }
        return normalizedArtist + "|" + normalizedTitle;
    }

    /** исполнитель: из тегов, а если их нет — из имени файла «Исполнитель - Название» */
    public static String artistOf(MessageObject messageObject) {
        String artist = null;
        try {
            artist = messageObject.getMusicAuthor(false);
        } catch (Throwable ignore) {
        }
        if (!TextUtils.isEmpty(artist)) {
            return cleanArtist(artist);
        }
        final String[] fromName = splitFileName(messageObject);
        return fromName == null ? null : fromName[0];
    }

    /** название трека: из тегов, иначе из имени файла */
    public static String titleOf(MessageObject messageObject) {
        String title = null;
        try {
            title = messageObject.getMusicTitle(false);
        } catch (Throwable ignore) {
        }
        if (!TextUtils.isEmpty(title)) {
            final String cleaned = cleanTitle(title);
            final String[] fromName = splitFileName(messageObject);
            if (fromName != null && editionTokens(cleaned).isEmpty() && !editionTokens(fromName[1]).isEmpty()) {
                return cleaned + " (" + editionLabel(fromName[1]) + ")";
            }
            return cleaned;
        }
        final String[] fromName = splitFileName(messageObject);
        if (fromName != null) {
            return fromName[1];
        }
        String name = null;
        try {
            name = messageObject.getFileName();
        } catch (Throwable ignore) {
        }
        return TextUtils.isEmpty(name) ? null : cleanTitle(stripExtension(name));
    }

    private static boolean isGenericTitle(String title) {
        final String value = norm(title);
        return value.isEmpty() || value.equals("audio") || value.equals("track") || value.equals("music")
                || value.equals("unknown") || value.equals("untitled") || value.matches("track [0-9]+");
    }

    private static String[] splitFileName(MessageObject messageObject) {
        String name = null;
        try {
            name = messageObject.getFileName();
        } catch (Throwable ignore) {
        }
        if (TextUtils.isEmpty(name)) {
            return null;
        }
        name = stripExtension(name).replace('_', ' ').trim();
        // «01. Artist - Title» → артист и название
        name = name.replaceFirst("^\\s*\\d{1,3}\\s*[.)-]\\s*", "");
        final int dash = name.indexOf(" - ");
        if (dash <= 0 || dash + 3 >= name.length()) {
            return null;
        }
        final String artist = cleanArtist(name.substring(0, dash));
        final String title = cleanTitle(name.substring(dash + 3));
        if (TextUtils.isEmpty(artist) || TextUtils.isEmpty(title)) {
            return null;
        }
        return new String[]{artist, title};
    }

    private static String stripExtension(String name) {
        final int dot = name.lastIndexOf('.');
        return dot > 0 && name.length() - dot <= 5 ? name.substring(0, dot) : name;
    }

    /** Remove only publishing/marketing suffixes; never erase remix or edition identity. */
    public static String cleanTitle(String title) {
        if (TextUtils.isEmpty(title)) return title;
        String result = title.replace('_', ' ');
        // Рип-мусор кодеков и битрейта: «Song AAC 128 kbps», «Song [MP3 320kbps]»,
        // «Song ~ FLAC ~ 256 kbps». Без этого запрос уходил с хвостом «AAC 128 kbps»,
        // и гейт совпадения названия отклонял верного кандидата у всех источников.
        result = result.replaceAll("(?i)[\\[\\(\\{~]?\\s*\\b(aac|mp3|m4a|ogg|opus|flac|wav|aiff|wma|ape)\\b\\s*[-–—]?\\s*\\d{2,3}\\s*(kbps|kbit/s|kb/s|bps)?\\s*[\\]\\)\\}~]?", " ");
        result = result.replaceAll("(?i)\\b\\d{2,3}\\s*(kbps|kbit/s|kb/s)\\b", " ");
        result = result.replaceAll("(?i)[\\s\\-–—~]+(aac|mp3|m4a|ogg|opus|flac|wav|aiff|wma|ape)[\\s~\\-–—]*$", "");
        result = result.replaceAll("(?i)\\s*[-–—]\\s*(official\\s+)?(music\\s+)?(video|audio|lyrics?|visuali[sz]er)\\s*$", "");
        result = result.replaceAll("[\\s~\\-–—]+$", "");
        result = result.replaceAll("\\(\\s*\\)|\\[\\s*\\]", "");
        result = result.replaceAll("\\s{2,}", " ").trim();
        return TextUtils.isEmpty(result) ? title.trim() : result;
    }

    /** у исполнителя убираем «- Topic», «VEVO» и список соавторов */
    public static String cleanArtist(String artist) {
        if (TextUtils.isEmpty(artist)) {
            return artist;
        }
        String result = artist.replace('_', ' ');
        result = result.replaceAll("(?i)\\s*-\\s*topic\\s*$", "");
        result = result.replaceAll("(?i)vevo\\s*$", "");
        final int cut = indexOfAny(result, new String[]{" feat.", " feat ", " ft.", " ft ", " & ", ", ", " x ", " vs "});
        if (cut > 0) {
            result = result.substring(0, cut);
        }
        result = result.replaceAll("\\s{2,}", " ").trim();
        return TextUtils.isEmpty(result) ? artist.trim() : result;
    }

    private static int indexOfAny(String text, String[] parts) {
        int best = -1;
        final String lower = text.toLowerCase(Locale.ROOT);
        for (String part : parts) {
            final int index = lower.indexOf(part);
            if (index > 0 && (best < 0 || index < best)) {
                best = index;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ кэш

    public static String getCached(String key) {
        if (TextUtils.isEmpty(key)) {
            return null;
        }
        final String cached = memory.get(key);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }
        final String saved = prefs().getString(key, null);
        if (saved != null) {
            memory.put(key, saved);
        }
        return TextUtils.isEmpty(saved) ? null : saved;
    }

    public static boolean has(String key) {
        return !TextUtils.isEmpty(getCached(key))
                && !TextUtils.isEmpty(prefs().getString(cacheMetaKey(key), null));
    }

    public static int getState(String key) {
        if (TextUtils.isEmpty(key)) {
            return STATE_NONE;
        }
        if (has(key)) {
            return STATE_FOUND;
        }
        synchronized (loading) {
            if (loading.contains(key)) {
                return STATE_LOADING;
            }
        }
        final long failed = prefs().getLong(failKey(key), 0);
        return failed > 0 && System.currentTimeMillis() - failed < RETRY_AFTER ? STATE_NOT_FOUND : STATE_NONE;
    }

    /**
     * Один и тот же текст не может принадлежать двум разным трекам.
     * Если источник уже отдавал эти же слова для другой песни — это чужой текст,
     * и показывать его нельзя (именно так «одна и та же песня» налипала на всё подряд).
     */
    private static String guardDuplicate(String key, String raw) {
        if (TextUtils.isEmpty(key) || TextUtils.isEmpty(raw)) return raw;
        try {
            final String hash = "txt_" + hashOf(raw);
            final String owner = prefs().getString(hash, null);
            if (!TextUtils.isEmpty(owner) && !owner.equals(key) && !sameTrackKey(owner, key)) {
                // Identical lyrics can be correct for covers, remixes, and alternate edits.
                // The old global de-duplication rule incorrectly hid those valid results.
                log("одинаковый текст найден и для другого релиза; сохраняем после проверки метаданных");
            }
            prefs().edit().putString(hash, key).apply();
        } catch (Throwable ignore) {
        }
        return raw;
    }

    /**
     * Один и тот же трек часто приходит с разными ключами: у одного файла теги есть,
     * у другого исполнитель вытащен из имени файла. Считаем такие ключи одним треком,
     * иначе защита от дублей отбирает текст у законного владельца.
     */
    private static boolean sameTrackKey(String a, String b) {
        if (TextUtils.isEmpty(a) || TextUtils.isEmpty(b)) {
            return false;
        }
        final int sepA = a.indexOf('|');
        final int sepB = b.indexOf('|');
        if (sepA < 0 || sepB < 0) {
            return false;
        }
        final String titleA = coreTitle(a.substring(sepA + 1));
        final String titleB = coreTitle(b.substring(sepB + 1));
        final String artistA = norm(stripFeat(a.substring(0, sepA)));
        final String artistB = norm(stripFeat(b.substring(0, sepB)));
        return !titleA.isEmpty() && titleA.equals(titleB)
                && (artistA.isEmpty() || artistB.isEmpty() || artistA.equals(artistB));
    }

    private static String cacheMetaKey(String key) {
        return "cache_meta_" + key;
    }

    private static String cacheIdentityValue(String artist, String title, int duration) {
        final String identity = norm(artist) + "|" + norm(title) + "|" + versionSignature(title);
        return "1|" + Math.max(0, duration) + "|" + hashOf(identity);
    }

    private static String cacheMetaValue(String raw, String artist, String title, int duration) {
        return cacheIdentityValue(artist, title, duration) + "|" + hashOf(raw);
    }

    private static String failKey(String key) {
        return "fail_" + FAIL_CACHE_VERSION + "_" + key;
    }

    private static String failMetaKey(String key) {
        return "fail_meta_" + FAIL_CACHE_VERSION + "_" + key;
    }

    private static boolean cacheMatches(String key, String raw, String artist, String title, int duration) {
        if (TextUtils.isEmpty(key) || TextUtils.isEmpty(raw)) {
            return false;
        }
        final String value = prefs().getString(cacheMetaKey(key), null);
        if (TextUtils.isEmpty(value)) {
            return false; // unbound legacy cache entries are never displayed
        }
        final String[] parts = value.split("\\|", -1);
        if (parts.length != 4 || !"1".equals(parts[0]) || !hashOf(raw).equals(parts[3])) {
            return false;
        }
        try {
            final int savedDuration = Integer.parseInt(parts[1]);
            final String identity = norm(artist) + "|" + norm(title) + "|" + versionSignature(title);
            return hashOf(identity).equals(parts[2]) && durationGate(duration, savedDuration);
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static void store(String key, String raw, String artist, String title, int duration) {
        if (TextUtils.isEmpty(key)) {
            return;
        }
        final SharedPreferences.Editor editor = prefs().edit();
        if (TextUtils.isEmpty(raw)) {
            // Уже найденный когда-то текст НЕ удаляем: неудачный повторный поиск —
            // это не повод терять то, что человек уже слушал. Именно так тексты
            // пропадали у ранее прослушанных треков.
            final boolean hadText = !TextUtils.isEmpty(prefs().getString(key, null));
            if (!hadText) {
                editor.remove(key).remove(cacheMetaKey(key));
                memory.remove(key);
            }
            // без сети запоминать неудачу нельзя: появится интернет — ищем снова сами
            boolean online = true;
            try {
                online = ApplicationLoader.isNetworkOnline();
            } catch (Throwable ignore) {
            }
            if (online && !hadText) {
                editor.putLong(failKey(key), System.currentTimeMillis())
                        .putString(failMetaKey(key), cacheIdentityValue(artist, title, duration));
            }
        } else {
            editor.putString(key, raw)
                    .putString(cacheMetaKey(key), cacheMetaValue(raw, artist, title, duration))
                    .remove(failKey(key)).remove(failMetaKey(key));
            memory.put(key, raw);
        }
        editor.apply();
    }

    public static void clearAll() {
        memory.clear();
        prefs().edit().clear().apply();
    }

    /** служебная запись склада, а не сохранённый текст песни */
    private static boolean isServiceKey(String key) {
        return key == null
                || key.startsWith("fail_")     // отметка о неудачном поиске
                || key.startsWith("off_")      // личный сдвиг синхронизации
                || key.startsWith("rej_")      // забракованный вручную текст
                || key.startsWith("txt_")      // владелец текста (защита от дублей)
                || key.startsWith("cache_meta_") // привязка к версии и длительности
                || key.startsWith("fail_meta_") // идентичность неудачного поиска
                || key.startsWith("learned")   // выученная поправка
                || key.equals("cache_version");
    }

    public static int savedCount() {
        try {
            int count = 0;
            for (java.util.Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
                // Раньше сюда попадали все служебные записи, и счётчик рос сам по себе,
                // даже когда ни одного нового текста не сохранялось.
                if (isServiceKey(entry.getKey())) {
                    continue;
                }
                final Object value = entry.getValue();
                if (value instanceof String && !((String) value).isEmpty()) {
                    count++;
                }
            }
            return count;
        } catch (Throwable e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ поиск

    /**
     * Запросить текст для трека. Если он уже в кэше — колбэк придёт сразу,
     * иначе уйдёт запрос в сеть, а колбэк вызовется на главном потоке, когда ответ придёт.
     */
    public static void request(MessageObject messageObject, Callback callback) {
        request(messageObject, false, callback);
    }

    /**
     * Прошлые версии складывали в кэш и чужие тексты — один раз чистим склад,
     * сохраняя личные сдвиги и выученную поправку.
     */
    private static boolean checkedCache;

    private static void ensureFreshCache() {
        if (checkedCache) {
            return;
        }
        checkedCache = true;
        try {
            final SharedPreferences p = prefs();
            if (p.getInt("cache_version", 1) >= 6) {
                return;
            }
            final SharedPreferences.Editor editor = p.edit();
            for (String name : new ArrayList<>(p.getAll().keySet())) {
                if (name.startsWith("off_") || name.startsWith("learned") || name.startsWith("rej_")) {
                    continue;
                }
                editor.remove(name);
            }
            editor.putInt("cache_version", 6).apply();
            memory.clear();
        } catch (Throwable ignore) {
        }
    }

    public static void request(MessageObject messageObject, boolean force, Callback callback) {
        ensureFreshCache();
        final String key = keyFor(messageObject);
        if (TextUtils.isEmpty(key)) {
            if (callback != null) {
                callback.onLyrics(key, null, STATE_NOT_FOUND);
            }
            return;
        }
        int cachedDuration = 0;
        try {
            cachedDuration = (int) messageObject.getDuration();
        } catch (Throwable ignore) {
        }
        final String cached = getCached(key);
        final String artist = artistOf(messageObject);
        final String title = titleOf(messageObject);
        if (!force && !TextUtils.isEmpty(cached)) {
            // Cached lyrics without identity/duration metadata are legacy and must be
            // re-verified online instead of being shown for a different edit/version.
            if (cacheMatches(key, cached, artist, title, cachedDuration)
                    && coverageGate(cached, cachedDuration)) {
                if (callback != null) {
                    callback.onLyrics(key, cached, STATE_FOUND);
                }
                return;
            }
            // Запись подозрительная (например, у этого файла другая длительность), поэтому
            // ищем заново — но старый текст оставляем на складе: если ничего лучше не
            // найдётся, пусть лучше будет он, чем пустой экран.
            log("кэш: запись для «" + key + "» не подтверждена для этой версии/длительности, ищем заново");
        }
        if (!force) {
            final long failed = prefs().getLong(failKey(key), 0);
            final String failedIdentity = prefs().getString(failMetaKey(key), null);
            final boolean sameFailedRequest = cacheIdentityValue(artist, title, cachedDuration).equals(failedIdentity);
            if (sameFailedRequest && failed > 0 && System.currentTimeMillis() - failed < RETRY_AFTER) {
                if (callback != null) callback.onLyrics(key, null, STATE_NOT_FOUND);
                return;
            } else if (failed > 0) {
                prefs().edit().remove(failKey(key)).remove(failMetaKey(key)).apply();
            }
        }
        synchronized (loading) {
            if (loading.contains(key)) {
                // поиск уже идёт — встаём в очередь, чтобы получить результат вместе со всеми
                if (callback != null) {
                    ArrayList<Callback> list = waiters.get(key);
                    if (list == null) {
                        list = new ArrayList<>();
                        waiters.put(key, list);
                    }
                    list.add(callback);
                    callback.onLyrics(key, null, STATE_LOADING);
                }
                return;
            }
            loading.add(key);
            if (callback != null) {
                ArrayList<Callback> list = waiters.get(key);
                if (list == null) {
                    list = new ArrayList<>();
                    waiters.put(key, list);
                }
                list.add(callback);
            }
        }
        if (callback != null) {
            callback.onLyrics(key, null, STATE_LOADING);
        }

        int durationSec = 0;
        try {
            durationSec = (int) messageObject.getDuration();
        } catch (Throwable ignore) {
        }
        final int duration = durationSec;
        final String rawTitle = safe(messageObject.getMusicTitle());
        final String path = pathOf(messageObject);
        final String rejected = prefs().getString("rej_" + key, null);
        pool.execute(() -> {
            String found = null;
            try {
                found = fetch(artist, title, duration, path, rejected);
                if (TextUtils.isEmpty(found) && !TextUtils.isEmpty(rawTitle) && !rawTitle.equalsIgnoreCase(title)) {
                    final String alternateTitle = cleanTitle(rawTitle);
                    if (versionCompatible(title, alternateTitle)) {
                        found = fetch(artist, alternateTitle, duration, path, rejected);
                    }
                }
            } catch (Throwable ignore) {
            }
            final String result = guardDuplicate(key, found);
            AndroidUtilities.runOnUIThread(() -> {
                final ArrayList<Callback> list;
                synchronized (loading) {
                    loading.remove(key);
                    list = waiters.remove(key);
                }
                store(key, result, artist, title, duration);
                final int state = TextUtils.isEmpty(result) ? STATE_NOT_FOUND : STATE_FOUND;
                if (list != null) {
                    for (int a = 0; a < list.size(); ++a) {
                        try {
                            list.get(a).onLyrics(key, result, state);
                        } catch (Throwable ignore) {
                        }
                    }
                }
                for (int a = 0; a < globalListeners.size(); ++a) {
                    try {
                        globalListeners.get(a).run();
                    } catch (Throwable ignore) {
                    }
                }
            });
        });
    }

    /** заранее поискать текст для следующего трека, чтобы он открылся мгновенно */
    public static void prefetch(MessageObject messageObject) {
        final String key = keyFor(messageObject);
        if (TextUtils.isEmpty(key)) {
            return;
        }
        final int duration = (int) Math.max(0, messageObject.getDuration());
        final String artist = artistOf(messageObject);
        final String title = titleOf(messageObject);
        final String cached = getCached(key);
        if (cacheMatches(key, cached, artist, title, duration)) {
            return;
        }
        synchronized (loading) {
            if (loading.contains(key)) {
                return;
            }
        }
        final long failed = prefs().getLong(failKey(key), 0);
        if (failed > 0 && System.currentTimeMillis() - failed < RETRY_AFTER) {
            return;
        }
        request(messageObject, false, null);
    }

    /** путь к скачанному файлу трека — из него читаются встроенные в теги тексты */
    private static String pathOf(MessageObject messageObject) {
        try {
            if (messageObject == null || messageObject.messageOwner == null) {
                return null;
            }
            final java.io.File file = FileLoader.getInstance(messageObject.currentAccount)
                    .getPathToMessage(messageObject.messageOwner);
            return file != null && file.exists() && file.length() > 0 ? file.getAbsolutePath() : null;
        } catch (Throwable e) {
            return null;
        }
    }

    // --------------------------------------------------------- сдвиг по трекам

    /** личный сдвиг текста для конкретного трека, мс */
    /** личный сдвиг текущего трека держим в памяти: его спрашивают по нескольку раз за кадр */
    private static String offsetCacheKey;
    private static int offsetCacheValue;

    public static int getOffset(String key) {
        if (TextUtils.isEmpty(key)) {
            return PengramConfig.getLyricsOffset() + learnedOffset();
        }
        final int personal = getTrackOffset(key);
        // у трека нет личного сдвига — берём тот, который приложение выучило на прошлых песнях
        return (personal != 0 ? personal : learnedOffset()) + PengramConfig.getLyricsOffset();
    }

    /**
     * Средний сдвиг, который пользователь задавал руками. Пока он ничего не двигал — ноль,
     * а дальше новые треки сразу идут с его поправкой, и трогать кнопки больше не нужно.
     */
    public static int learnedOffset() {
        if (!PengramConfig.isLyricsAuto()) {
            return 0;
        }
        return prefs().getInt("learned_offset", 0);
    }

    /** запомнить поправку пользователя (скользящее среднее — одна случайность ничего не ломает) */
    private static void learnOffset(int value) {
        final int learned = prefs().getInt("learned_offset", 0);
        final int count = Math.min(10, prefs().getInt("learned_count", 0)) + 1;
        final int updated = Math.max(-3000, Math.min(3000, learned + (value - learned) / count));
        prefs().edit().putInt("learned_offset", updated).putInt("learned_count", count).apply();
    }

    public static int getTrackOffset(String key) {
        if (TextUtils.isEmpty(key)) {
            return 0;
        }
        if (key.equals(offsetCacheKey)) {
            return offsetCacheValue;
        }
        final int value = prefs().getInt("off_" + key, 0);
        offsetCacheKey = key;
        offsetCacheValue = value;
        return value;
    }

    public static void setTrackOffset(String key, int value) {
        if (TextUtils.isEmpty(key)) {
            return;
        }
        value = Math.max(-10000, Math.min(10000, value));
        learnOffset(value);
        offsetCacheKey = key;
        offsetCacheValue = value;
        if (value == 0) {
            prefs().edit().remove("off_" + key).apply();
        } else {
            prefs().edit().putInt("off_" + key, value).apply();
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    /** результат одного источника */
    // --------------------------------------------------------- журнал подбора

    /** последние решения подбора: по ним видно, почему текст тот или не тот */
    private static final ArrayList<String> debugLines = new ArrayList<>();

    static void log(String message) {
        try {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("pengram-lyrics: " + message);
            }
        } catch (Throwable ignore) {
        }
        synchronized (debugLines) {
            debugLines.add(message);
            while (debugLines.size() > 120) {
                debugLines.remove(0);
            }
        }
    }

    public static ArrayList<String> debugLog() {
        synchronized (debugLines) {
            return new ArrayList<>(debugLines);
        }
    }

    // --------------------------------------------------------- проверка совпадения

    /** Normalize punctuation/diacritics but preserve meaningful edition words in parentheses. */
    private static String norm(String value) {
        if (value == null) {
            return "";
        }
        String text = java.text.Normalizer.normalize(value.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{Mn}+", "");
        final StringBuilder out = new StringBuilder(text.length());
        for (int a = 0; a < text.length(); ++a) {
            final char c = text.charAt(a);
            if (Character.isLetterOrDigit(c)) {
                out.append(c);
            } else if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') {
                out.append(' ');
            }
        }
        final StringBuilder cleaned = new StringBuilder(out.length());
        for (String token : out.toString().trim().split("\\s+")) {
            if (token.isEmpty() || isNoiseToken(token)) {
                continue;
            }
            if (cleaned.length() > 0) cleaned.append(' ');
            cleaned.append(token);
        }
        return cleaned.toString();
    }

    /**
     * Кириллица → латиница (каноническая транслитерация для сравнения).
     * Каталоги пишут русские имена то кириллицей, то латиницей («Трофимов»
     * против «Trofimov») — без этого гейты честно отклоняли верного кандидата.
     * Используется только как дополнительная форма равенства при сравнении.
     */
    private static String transliterate(String value) {
        if (value == null) {
            return "";
        }
        final String lowered = value.toLowerCase(Locale.ROOT);
        final StringBuilder out = new StringBuilder(lowered.length() * 2);
        for (int a = 0; a < lowered.length(); ++a) {
            final char c = lowered.charAt(a);
            switch (c) {
                case 'а': out.append('a'); break;
                case 'б': out.append('b'); break;
                case 'в': out.append('v'); break;
                case 'г': out.append('g'); break;
                case 'д': out.append('d'); break;
                case 'е': out.append('e'); break;
                case 'ё': out.append('e'); break;
                case 'ж': out.append("zh"); break;
                case 'з': out.append('z'); break;
                case 'и': out.append('i'); break;
                case 'й': out.append('y'); break;
                case 'к': out.append('k'); break;
                case 'л': out.append('l'); break;
                case 'м': out.append('m'); break;
                case 'н': out.append('n'); break;
                case 'о': out.append('o'); break;
                case 'п': out.append('p'); break;
                case 'р': out.append('r'); break;
                case 'с': out.append('s'); break;
                case 'т': out.append('t'); break;
                case 'у': out.append('u'); break;
                case 'ф': out.append('f'); break;
                case 'х': out.append("kh"); break;
                case 'ц': out.append("ts"); break;
                case 'ч': out.append("ch"); break;
                case 'ш': out.append("sh"); break;
                case 'щ': out.append("shch"); break;
                case 'ъ': break;
                case 'ы': out.append('y'); break;
                case 'ь': break;
                case 'э': out.append('e'); break;
                case 'ю': out.append("yu"); break;
                case 'я': out.append("ya"); break;
                default: out.append(c); break;
            }
        }
        return out.toString();
    }

    private static boolean isNoiseToken(String token) {
        // ремастер — та же запись с другой мастеринг-презентацией, а не другая
        // версия трека: как «official audio» гасим, а не считаем edition-токеном
        return token.equals("official") || token.equals("audio") || token.equals("video")
                || token.equals("lyrics") || token.equals("lyric") || token.equals("visualizer")
                || token.equals("visualiser") || token.equals("hd") || token.equals("hq")
                || token.equals("remaster") || token.equals("remastered")
                || token.equals("vevo")
                // кодек-токены рипов — не часть названия ни у нас, ни у кандидата
                || token.equals("aac") || token.equals("mp3") || token.equals("m4a")
                || token.equals("ogg") || token.equals("opus") || token.equals("flac")
                || token.equals("wav") || token.equals("aiff") || token.equals("wma")
                || token.equals("ape") || token.equals("kbps") || token.equals("kbit");
    }

    private static java.util.HashSet<String> editionTokens(String value) {
        final java.util.HashSet<String> result = new java.util.HashSet<>();
        final ArrayList<String> words = tokens(value);
        for (int i = 0; i < words.size(); ++i) {
            final String word = words.get(i);
            if (word.equals("remix") || word.equals("rework") || word.equals("bootleg")
                    || word.equals("mashup") || word.equals("flip")) {
                result.add("remix");
            }
            if (word.equals("live") || word.equals("concert") || word.equals("unplugged")) result.add("live");
            if (word.equals("acoustic")) result.add("acoustic");
            if (word.equals("instrumental")) result.add("instrumental");
            if (word.equals("acapella")) result.add("acapella");
            if (word.equals("karaoke")) result.add("karaoke");
            if (word.equals("clean") || word.equals("censored")) result.add("clean");
            if (word.equals("explicit") || word.equals("uncensored")) result.add("explicit");
            if (word.equals("cover")) result.add("cover");
            if (word.equals("demo")) result.add("demo");
            if (word.equals("slowed") || word.equals("sloweddown")) result.add("slowed");
            if (word.equals("reverb")) result.add("reverb");
            if (word.equals("sped") || word.equals("speedup") || word.equals("spedup") || word.equals("nightcore")
                    || word.equals("speed") && i + 1 < words.size() && words.get(i + 1).equals("up")) result.add("sped");
            if (word.equals("radio") && i + 1 < words.size() && words.get(i + 1).equals("edit")) result.add("radio_edit");
            if ((word.equals("extended") || word.equals("club") || word.equals("original"))
                    && i + 1 < words.size() && words.get(i + 1).equals("mix")) result.add(word + "_mix");
            if (word.equals("edit") && (i == 0 || !words.get(i - 1).equals("radio"))) result.add("edit");
        }
        return result;
    }

    private static String versionSignature(String value) {
        final java.util.ArrayList<String> sorted = new java.util.ArrayList<>(editionTokens(value));
        java.util.Collections.sort(sorted);
        return android.text.TextUtils.join(",", sorted);
    }

    /** Вырезать группы в скобках/квадратах целиком: переводы и транслитерации
     *  («мои песни опопсели (my songs have gone pop)», «артист (artist)») — не часть
     *  названия. Издание (live/remix/…) при этом не теряется: editionTokens
     *  работает по полному названию независимо. */
    private static String stripParenGroups(String value) {
        if (value == null) {
            return "";
        }
        final StringBuilder out = new StringBuilder(value.length());
        int depth = 0;
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (c == '(' || c == '[') {
                depth++;
            } else if (c == ')' || c == ']') {
                if (depth > 0) {
                    depth--;
                }
            } else if (depth == 0) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String coreTitle(String value) {
        final ArrayList<String> all = tokens(stripParenGroups(value));
        final ArrayList<String> core = new ArrayList<>();
        final int remixAt = firstEditionWord(all, "remix");
        final int liveAt = firstEditionWord(all, "live");
        for (int i = 0; i < all.size(); ++i) {
            if ((remixAt > 0 && i > remixAt) || (liveAt > 0 && i > liveAt)) {
                // DJ/venue descriptors after a suffix identify the edition, not the song title.
                continue;
            }
            final String word = all.get(i);
            if (isEditionWord(word)) continue;
            if ((word.equals("radio") || word.equals("extended") || word.equals("club") || word.equals("original"))
                    && i + 1 < all.size() && all.get(i + 1).equals("mix")) continue;
            if (word.equals("mix") && i > 0 && (all.get(i - 1).equals("radio") || all.get(i - 1).equals("extended")
                    || all.get(i - 1).equals("club") || all.get(i - 1).equals("original"))) continue;
            core.add(word);
        }
        return android.text.TextUtils.join(" ", core);
    }

    private static int firstEditionWord(ArrayList<String> words, String category) {
        for (int i = 0; i < words.size(); ++i) {
            final String word = words.get(i);
            if (category.equals("remix") && (word.equals("remix") || word.equals("rework")
                    || word.equals("bootleg") || word.equals("mashup") || word.equals("flip"))) return i;
            if (category.equals("live") && (word.equals("live") || word.equals("concert") || word.equals("unplugged"))) return i;
        }
        return -1;
    }

    private static boolean isEditionWord(String word) {
        return word.equals("remix") || word.equals("rework") || word.equals("bootleg") || word.equals("mashup")
                || word.equals("flip") || word.equals("live") || word.equals("concert") || word.equals("unplugged")
                || word.equals("acoustic") || word.equals("instrumental") || word.equals("acapella")
                || word.equals("karaoke") || word.equals("cover") || word.equals("clean") || word.equals("censored")
                || word.equals("explicit") || word.equals("uncensored") || word.equals("demo") || word.equals("slowed") || word.equals("sloweddown") || word.equals("reverb") || word.equals("sped")
                || word.equals("speedup") || word.equals("spedup") || word.equals("nightcore") || word.equals("edit");
    }

    private static boolean versionCompatible(String a, String b) {
        return editionTokens(a).equals(editionTokens(b));
    }

    private static String editionLabel(String value) {
        final java.util.HashSet<String> editions = editionTokens(value);
        if (editions.contains("remix")) return "Remix";
        if (editions.contains("live")) return "Live";
        if (editions.contains("acoustic")) return "Acoustic";
        if (editions.contains("instrumental")) return "Instrumental";
        if (editions.contains("karaoke")) return "Karaoke";
        if (editions.contains("cover")) return "Cover";
        if (editions.contains("demo")) return "Demo";
        if (editions.contains("slowed")) return "Slowed";
        if (editions.contains("sped")) return "Sped Up";
        if (editions.contains("radio_edit")) return "Radio Edit";
        return editions.isEmpty() ? "" : editions.iterator().next();
    }

    private static float cyrillicRatio(String text) {
        if (TextUtils.isEmpty(text)) return 0f;
        int letters = 0, cyrillic = 0;
        for (int i = 0, limit = Math.min(text.length(), 4000); i < limit; i++) {
            final char c = text.charAt(i);
            if (!Character.isLetter(c)) continue;
            letters++;
            if (c >= 0x0400 && c <= 0x04FF) cyrillic++;
        }
        return letters == 0 ? 0f : cyrillic / (float) letters;
    }

    private static boolean sameLanguage(String artist, String title, String lyrics) {
        final float wanted = cyrillicRatio(title);
        final float found = cyrillicRatio(lyrics);
        return !(wanted > 0.5f && found < 0.2f) && !(wanted < 0.15f && found > 0.6f);
    }

    private static int editDistanceAtMostOne(String a, String b) {
        if (a.equals(b)) return 0;
        if (Math.abs(a.length() - b.length()) > 1) return 2;
        int i = 0, j = 0, edits = 0;
        while (i < a.length() && j < b.length()) {
            if (a.charAt(i) == b.charAt(j)) { i++; j++; continue; }
            if (++edits > 1) return 2;
            if (a.length() > b.length()) i++;
            else if (b.length() > a.length()) j++;
            else { i++; j++; }
        }
        if (i < a.length() || j < b.length()) edits++;
        return edits;
    }

    private static ArrayList<String> tokens(String value) {
        final ArrayList<String> out = new ArrayList<>();
        final String text = norm(value);
        if (text.isEmpty()) return out;
        for (String word : text.split(" ")) {
            if (word.length() > 1 || Character.isDigit(word.charAt(0))) out.add(word);
        }
        return out;
    }

    /**
     * Совпадение токенов с учётом транслита: кириллический токен равен
     * латинскому, если транслитерация одного совпала с другим («трофимов»
     * ↔ «trofimov»). Размеры списков токенов не меняются — размерные условия
     * гейтов (common ≥ small и подобные) работают как раньше.
     */
    private static boolean tokenMatch(String left, String right) {
        if (left.equals(right)) {
            return true;
        }
        if (left.length() >= 5 && right.length() >= 5 && editDistanceAtMostOne(left, right) <= 1) {
            return true;
        }
        return transliterate(left).equals(right) || transliterate(right).equals(left);
    }

    private static int commonTokens(ArrayList<String> a, ArrayList<String> b) {
        final java.util.HashSet<Integer> used = new java.util.HashSet<>();
        int common = 0;
        for (String left : a) {
            for (int i = 0; i < b.size(); ++i) {
                if (used.contains(i)) continue;
                final String right = b.get(i);
                if (tokenMatch(left, right)) {
                    used.add(i);
                    common++;
                    break;
                }
            }
        }
        return common;
    }

    /**
     * Совпадение токенов имени исполнителя: как commonTokens, плюс префиксное
     * совпадение («Трофим» из ID3 против «Трофимов» в каталоге). Только здесь:
     * названия песен такой вольности не получают, а чужое имя всё равно
     * отсекают название трека и длительность.
     */
    private static int commonArtistTokens(ArrayList<String> a, ArrayList<String> b) {
        final java.util.HashSet<Integer> used = new java.util.HashSet<>();
        int common = 0;
        for (String left : a) {
            for (int i = 0; i < b.size(); ++i) {
                if (used.contains(i)) continue;
                final String right = b.get(i);
                if (tokenMatch(left, right) || artistPrefixMatch(left, right)) {
                    used.add(i);
                    common++;
                    break;
                }
            }
        }
        return common;
    }

    private static boolean artistPrefixMatch(String a, String b) {
        final int min = Math.min(a.length(), b.length());
        if (min < 4 || Math.abs(a.length() - b.length()) > 3) {
            return false;
        }
        if (a.startsWith(b) || b.startsWith(a)) {
            return true;
        }
        // «Трофим» ↔ «Trofimov»: префикс сравниваем и в транслит-форме
        final String latinA = transliterate(a);
        final String latinB = transliterate(b);
        return latinA.startsWith(latinB) || latinB.startsWith(latinA);
    }

    private static boolean titleGate(String wantTitle, String gotTitle) {
        if (titleGateExact(wantTitle, gotTitle)) return true;
        // «Поручик - Трофимов Сергей» в ID3 против каталожного «Поручик»:
        // хвост после последнего « - » — оформление файла (автор, часть
        // серии), а не часть названия. Пробуем голову с обеих сторон;
        // издание (live/remix/…) обязано совпасть уже в titleGateExact.
        final String wantHead = headBeforeDash(wantTitle);
        if (wantHead != null && titleGateExact(wantHead, gotTitle)) return true;
        final String gotHead = headBeforeDash(gotTitle);
        return gotHead != null && titleGateExact(wantTitle, gotHead);
    }

    private static boolean titleGateExact(String wantTitle, String gotTitle) {
        if (!versionCompatible(wantTitle, gotTitle)) return false;
        if (norm(wantTitle).equals(norm(gotTitle))) return true;
        if (transliterate(norm(wantTitle)).equals(norm(gotTitle))
                || transliterate(norm(gotTitle)).equals(norm(wantTitle))) return true;
        final ArrayList<String> want = tokens(coreTitle(wantTitle));
        final ArrayList<String> got = tokens(coreTitle(gotTitle));
        if (want.isEmpty() || got.isEmpty()) return false;
        final int common = commonTokens(want, got);
        final int small = Math.min(want.size(), got.size());
        final int big = Math.max(want.size(), got.size());
        return common >= small && big - small <= 1;
    }

    /** голова названия до последнего « - »; null, если разделителя нет */
    private static String headBeforeDash(String title) {
        if (TextUtils.isEmpty(title)) {
            return null;
        }
        final int dash = title.lastIndexOf(" - ");
        if (dash <= 0) {
            return null;
        }
        final String head = title.substring(0, dash).trim();
        return head.isEmpty() ? null : head;
    }

    private static boolean artistGate(String wantArtist, String gotArtist) {
        if (TextUtils.isEmpty(wantArtist)) return true;
        if (TextUtils.isEmpty(gotArtist)) return false;
        final String wantLead = stripFeat(wantArtist);
        final String gotLead = stripFeat(gotArtist);
        final String wantNorm = norm(wantLead);
        final String gotNorm = norm(gotLead);
        if (wantNorm.equals(gotNorm)) return true;
        if (transliterate(wantNorm).equals(gotNorm) || transliterate(gotNorm).equals(wantNorm)) return true;
        final ArrayList<String> want = tokens(stripParenGroups(wantLead));
        final ArrayList<String> got = tokens(stripParenGroups(gotLead));
        if (want.isEmpty() || got.isEmpty()) return false;
        final int common = commonArtistTokens(want, got);
        final int min = Math.min(want.size(), got.size());
        final int max = Math.max(want.size(), got.size());
        // Числовые токены имени («Baby 19») — отличительный признак исполнителя:
        // кандидат без такого токена или с другим — другой исполнитель, даже
        // если все слова совпали («Baby» проходил в «Baby 19» и приносил
        // чужой текст на трек с похожей длительностью).
        if (!digitTokensEqual(want, got)) {
            return false;
        }
        // Каталог может перечислять обоих исполнителей («зизи,вайсоянг»): после
        // stripFeat на одной стороне останется лид, на другой — полный список.
        // Если меньшая сторона целиком внутри большей, а разница — один
        // соисполнитель, это тот же исполнитель, а не чужой трек.
        return common >= min && (common / (float) max >= 0.6f || max - min <= 1);
    }

    private static boolean digitTokensEqual(ArrayList<String> want, ArrayList<String> got) {
        boolean wantHas = false;
        boolean gotHas = false;
        for (int i = 0; i < want.size(); ++i) {
            if (isAllDigits(want.get(i))) {
                wantHas = true;
                break;
            }
        }
        for (int i = 0; i < got.size(); ++i) {
            if (isAllDigits(got.get(i))) {
                gotHas = true;
                break;
            }
        }
        if (wantHas != gotHas) {
            return false;
        }
        if (!wantHas) {
            return true;
        }
        for (int i = 0; i < want.size(); ++i) {
            final String token = want.get(i);
            if (isAllDigits(token) && !got.contains(token)) {
                return false;
            }
        }
        for (int i = 0; i < got.size(); ++i) {
            final String token = got.get(i);
            if (isAllDigits(token) && !want.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAllDigits(String token) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        for (int i = 0; i < token.length(); ++i) {
            if (!Character.isDigit(token.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean durationGate(int wantSeconds, int gotSeconds) {
        if (wantSeconds <= 0 || gotSeconds <= 0) return true;
        final float allowed = Math.max(5f, wantSeconds * 0.02f);
        return Math.abs(wantSeconds - gotSeconds) <= allowed;
    }

    /**
     * Текст должен покрывать песню: пара строк на трёхминутный трек — это мусор,
     * а не слова песни.
     */
    private static boolean coverageGate(String raw, int wantSeconds) {
        if (TextUtils.isEmpty(raw)) {
            return false;
        }
        final ArrayList<Line> parsed = parse(raw);
        int textLines = 0;
        int letters = 0;
        long first = -1;
        long last = -1;
        for (int a = 0; a < parsed.size(); ++a) {
            final Line line = parsed.get(a);
            if (line.text != null && line.text.trim().length() > 0) {
                textLines++;
                letters += line.text.trim().length();
            }
            if (line.time >= 0) {
                if (first < 0) {
                    first = line.time;
                }
                last = Math.max(last, line.time);
            }
        }
        final int minLines = wantSeconds > 0 && wantSeconds < 180 ? 2 : 3;
        final int minLetters = wantSeconds > 0 && wantSeconds < 180 ? 32 : 50;
        if (textLines < minLines || letters < minLetters) {
            return false;
        }
        if (wantSeconds > 0 && first >= 0 && last > first) {
            final float span = (last - first) / 1000f;
            return span >= wantSeconds * 0.25f;
        }
        return true;
    }

    /**
     * Вырезать целые рекламные строки сервисов («Lyrics powered by …» и т.п.).
     * Только короткие строки, целиком про источники: настоящие слова песен с
     * такими именами не трогаем.
     */
    private static String stripPromoLines(String raw) {
        if (TextUtils.isEmpty(raw) || !raw.contains("\n")) {
            return raw;
        }
        final String[] lines = raw.split("\n", -1);
        StringBuilder rebuilt = null;
        for (int i = 0; i < lines.length; i++) {
            if (isPromoLine(lines[i])) {
                if (rebuilt == null) {
                    rebuilt = new StringBuilder(raw.length());
                    for (int j = 0; j < i; j++) {
                        if (j > 0) {
                            rebuilt.append('\n');
                        }
                        rebuilt.append(lines[j]);
                    }
                }
                continue;
            }
            if (rebuilt != null) {
                if (rebuilt.length() > 0) {
                    rebuilt.append('\n');
                }
                rebuilt.append(lines[i]);
            }
        }
        return rebuilt == null ? raw : rebuilt.toString().trim();
    }

    private static boolean isPromoLine(String line) {
        if (line == null) {
            return false;
        }
        final String t = line.trim().toLowerCase(java.util.Locale.ROOT);
        if (t.isEmpty() || t.length() > 120) {
            return false;
        }
        final boolean mentionsSource = t.contains("musixmatch") || t.contains("lrclib")
                || t.contains("genius.com") || t.contains("azlyrics");
        if (!mentionsSource) {
            return false;
        }
        return t.startsWith("lyrics") || t.contains("powered by") || t.contains("generated by")
                || t.contains("provided by") || t.replace("*", "").replace("-", "").replace("~", "").trim().equals("musixmatch")
                || t.replace("*", "").replace("-", "").replace("~", "").trim().equals("lrclib");
    }

    /**
     * Влезает ли таймкод-текст в длительность трека: последняя строка не должна
     * заканчиваться сильно позже конца трека — такой текст почти наверняка от
     * другой версии (ремикс, live). Текст без таймкодов не судим.
     */
    private static boolean fitsDuration(String raw, int wantSeconds) {
        long last = -1;
        for (Line line : parse(raw)) {
            if (line.time > last) {
                last = line.time;
            }
            if (line.wordTimes != null) {
                for (long wt : line.wordTimes) {
                    if (wt > last) {
                        last = wt;
                    }
                }
            }
        }
        if (last < 0) {
            return true;
        }
        final long limit = wantSeconds * 1000L + Math.max(20000L, wantSeconds * 70L);
        return last <= limit;
    }

    /** окончательный фильтр: пустое, слишком короткое и чужое по языку не пропускаем */
    private static String accept(String raw, String artist, String title, int duration,
                                 String rejected, String source, boolean verified) {
        raw = stripPromoLines(raw);
        if (TextUtils.isEmpty(raw) || raw.trim().length() < 24) {
            return null;
        }
        if (duration > 0 && !fitsDuration(raw, duration)) {
            log(source + ": отсев — таймкоды длиннее трека на " + duration + " с (чужая версия)");
            return null;
        }
        // язык проверяем только у источников, которые не сверяли сам трек:
        // у русских исполнителей сплошь и рядом английские названия
        if (!verified && !sameLanguage(artist, title, raw)) {
            log(source + ": отсев — язык текста не совпал с названием");
            return null;
        }
        if (!coverageGate(raw, duration)) {
            log(source + ": отсев — текст слишком короткий для трека на " + duration + " с");
            return null;
        }
        final boolean rejectedText = !TextUtils.isEmpty(rejected)
                && (rejected.equals(hashOf(raw)) || rejected.equals(Integer.toHexString(legacyHashOf(raw))));
        if (rejectedText) {
            log(source + ": отсев — этот текст уже забракован вручную");
            return null;   // этот текст пользователь уже забраковал
        }
        return raw;
    }

    static String hashOf(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        try {
            final byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.trim().getBytes(StandardCharsets.UTF_8));
            final StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte b : digest) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return out.toString();
        } catch (Throwable ignore) {
            return Integer.toHexString(legacyHashOf(raw));
        }
    }

    private static int legacyHashOf(String raw) {
        int hash = 7;
        final String text = raw == null ? "" : raw.trim();
        for (int a = 0; a < text.length(); ++a) hash = hash * 31 + text.charAt(a);
        return hash;
    }

    /**
     * «Текст не тот»: забываем найденное, запоминаем отпечаток, чтобы второй раз
     * его не подсунуть, и ищем заново.
     */
    public static void reject(String key) {
        if (TextUtils.isEmpty(key)) {
            return;
        }
        final String cached = getCached(key);
        final SharedPreferences.Editor editor = prefs().edit();
        if (!TextUtils.isEmpty(cached)) {
            editor.putString("rej_" + key, hashOf(cached));
            editor.remove("txt_" + hashOf(cached));
        }
        editor.remove(key).remove(cacheMetaKey(key)).remove(failKey(key)).remove(failMetaKey(key)).apply();
        memory.remove(key);
    }

    private static class Found {
        final String raw;
        final boolean synced;
        final boolean words;
        final int priority;
        /** штраф за концовку таймкодов далеко от конца трека (чужая версия/ранняя редакция) */
        final int fitPenalty;

        Found(String raw, int priority) {
            this(raw, priority, 0);
        }

        Found(String raw, int priority, int durationSeconds) {
            this.raw = raw;
            boolean hasSync = false;
            boolean hasWords = false;
            int penalty = 0;
            if (raw != null) {
                final ArrayList<Line> lines = parse(raw);
                hasSync = hasTimings(lines);
                for (Line line : lines) {
                    if (line.hasWords()) {
                        hasWords = true;
                        break;
                    }
                }
                penalty = fitPenalty(lines, durationSeconds);
            }
            this.synced = hasSync;
            // раньше тут было raw.contains("<"): любой '<' (разметка, «<3») считался
            // пословным таймингом, поиск останавливался, а караоке не получало слов
            this.words = hasWords;
            this.priority = priority;
            this.fitPenalty = penalty;
        }

        int score() {
            return (words ? 0 : synced ? 10 : 100) + priority + fitPenalty;
        }
    }

    /**
     * Насколько последняя метка времени близка к концу трека. Таймкоды,
     * оборванные на середине (текст от короткой/радио-версии), и текст без
     * длительности для сравнения не штрафуем сильно: 0 — в пределах нормы.
     */
    private static int fitPenalty(ArrayList<Line> lines, int durationSeconds) {
        if (durationSeconds <= 0) {
            return 0;
        }
        long last = -1;
        for (Line line : lines) {
            if (line.time > last) {
                last = line.time;
            }
            if (line.wordTimes != null) {
                for (long wt : line.wordTimes) {
                    if (wt > last) {
                        last = wt;
                    }
                }
            }
        }
        if (last < 0) {
            return 0;
        }
        final long ratioPercent = last * 100L / (durationSeconds * 1000L);
        if (ratioPercent >= 65) {
            return 0;
        }
        if (ratioPercent >= 45) {
            return 2;
        }
        return 5;
    }

    /**
     * Опрашиваем все разрешённые источники сразу и забираем лучший ответ:
     * пословный караоке-текст лучше обычного синхронного, тот — лучше простого текста.
     * Встроенный в файл текст проверяется первым и возвращается мгновенно.
     */
    private static String fetch(String artist, String title, int duration, String path, String rejected) {
        String matchedArtist = artist == null ? "" : artist;
        String matchedTitle = title == null ? "" : title;
        final int source = PengramConfig.getLyricsSource();
        EmbeddedAudio embeddedAudio = null;
        if (source == PengramConfig.LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_FILE
                || TextUtils.isEmpty(matchedArtist) || TextUtils.isEmpty(matchedTitle) || looksLikeFilename(matchedTitle, path)) {
            embeddedAudio = readEmbedded(path);
            if (embeddedAudio != null) {
                if (TextUtils.isEmpty(matchedArtist) && !TextUtils.isEmpty(embeddedAudio.artist)) {
                    matchedArtist = cleanArtist(embeddedAudio.artist);
                }
                if ((TextUtils.isEmpty(matchedTitle) || looksLikeFilename(matchedTitle, path))
                        && !TextUtils.isEmpty(embeddedAudio.title)) {
                    matchedTitle = cleanTitle(embeddedAudio.title);
                } else if (!TextUtils.isEmpty(embeddedAudio.title) && editionTokens(matchedTitle).isEmpty()
                        && !editionTokens(embeddedAudio.title).isEmpty()) {
                    matchedTitle += " (" + editionLabel(embeddedAudio.title) + ")";
                }
            }
        }
        if (TextUtils.isEmpty(matchedTitle)) return null;
        final String queryArtist = matchedArtist;
        final String queryTitle = matchedTitle;

        if (source == PengramConfig.LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_FILE) {
            final String embedded = embeddedAudio == null ? null : embeddedAudio.lyrics;
            final String checkedEmbedded = accept(embedded, queryArtist, queryTitle, duration, rejected,
                    "embedded", true);
            if (!TextUtils.isEmpty(checkedEmbedded)) return checkedEmbedded;
            if (source == PengramConfig.LYRICS_SOURCE_FILE) return null;
        }

        final ArrayList<Callable<Found>> tasks = new ArrayList<>();
        if (source == PengramConfig.LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_LRCLIB) {
            tasks.add(() -> wrap(accept(fetchLrclib(queryArtist, queryTitle, duration), queryArtist, queryTitle, duration, rejected, "lrclib", true), 1, duration));
        }
        if (source == PengramConfig.LYRICS_SOURCE_AUTO) {
            tasks.add(() -> wrap(accept(fetchDeezer(queryArtist, queryTitle, duration), queryArtist, queryTitle, duration, rejected, "deezer", true), 2, duration));
        }
        if (source == PengramConfig.LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_MUSIXMATCH) {
            tasks.add(() -> wrap(accept(fetchMusixmatch(queryArtist, queryTitle, duration), queryArtist, queryTitle, duration, rejected, "musixmatch", true), 3, duration));
        }
        if (source == PengramConfig.LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_GENIUS) {
            tasks.add(() -> wrap(accept(fetchGenius(queryArtist, queryTitle), queryArtist, queryTitle, duration, rejected, "genius", true), 4));
        }
        if (source == PengramConfig.LYRICS_SOURCE_AUTO) {
            tasks.add(() -> wrap(accept(fetchBinimum(queryArtist, queryTitle, duration), queryArtist, queryTitle, duration, rejected, "binimum", true), 5, duration));
        }
        // BetterLyrics (TTML): в авто-режиме — самый низкий приоритет; явный выбор источника работает как раньше
        if (source == PengramConfig.LYRICS_SOURCE_AUTO || source == PengramConfig.LYRICS_SOURCE_BETTERLYRICS) {
            tasks.add(() -> wrap(accept(fetchBetterLyrics(queryArtist, queryTitle, duration), queryArtist, queryTitle, duration, rejected, "betterlyrics", true), 6, duration));
        }
        // Text-only endpoints are deliberately excluded: they provide no recording metadata,
        // so a plausible-looking response cannot be identity-checked.
        // CompletionService: результаты забираем в порядке готовности, а не очереди
        // отправки — медленный первый источник больше не держит готовый второй.
        final java.util.concurrent.ExecutorCompletionService<Found> completion =
                new java.util.concurrent.ExecutorCompletionService<>(sourcePool);
        final ArrayList<Future<Found>> futures = new ArrayList<>();
        for (Callable<Found> task : tasks) {
            try {
                futures.add(completion.submit(task));
            } catch (Throwable ignore) {
            }
        }

        final long deadline = System.currentTimeMillis() + SEARCH_DEADLINE;
        Found best = null;
        int pending = futures.size();
        while (pending > 0) {
            final long left = deadline - System.currentTimeMillis();
            Found value = null;
            try {
                final Future<Found> done = left > 0
                        ? completion.poll(left, TimeUnit.MILLISECONDS)
                        : completion.poll();
                if (done == null) {
                    break;
                }
                pending--;
                value = done.get();
            } catch (Throwable ignore) {
                pending--;
            }
            if (value == null) continue;
            if (best == null || value.score() < best.score()) best = value;
            if (best.words) break;
        }
        for (Future<Found> future : futures) {
            try { future.cancel(true); } catch (Throwable ignore) { }
        }
        log("итог для «" + matchedArtist + " — " + matchedTitle + "»: "
                + (best == null ? "текст не найден" : "источник №" + best.priority
                + (best.words ? ", пословный" : best.synced ? ", с таймингами" : ", обычный")));
        return best == null ? null : best.raw;
    }

    private static boolean looksLikeFilename(String title, String path) {
        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(path)) return false;
        final String fileName = new java.io.File(path).getName();
        return norm(title).equals(norm(stripExtension(fileName)));
    }

    private static final class EmbeddedAudio {
        String artist;
        String title;
        String lyrics;
    }

    private static Found wrap(String raw, int priority) {
        return wrap(raw, priority, 0);
    }

    private static Found wrap(String raw, int priority, int durationSeconds) {
        return TextUtils.isEmpty(raw) ? null : new Found(raw, priority, durationSeconds);
    }

    /** Read lyric text and ID3 identity from the same local file. */
    private static EmbeddedAudio readEmbedded(String path) {
        if (TextUtils.isEmpty(path)) return null;
        try {
            final java.io.File file = new java.io.File(path);
            if (!file.exists() || file.length() <= 0) return null;
            final org.telegram.messenger.audioinfo.AudioInfo info =
                    org.telegram.messenger.audioinfo.AudioInfo.getAudioInfo(file);
            if (info == null) return null;
            final EmbeddedAudio result = new EmbeddedAudio();
            result.artist = info.getArtist();
            result.title = info.getTitle();
            final String lyrics = info.getLyrics();
            result.lyrics = TextUtils.isEmpty(lyrics) || lyrics.trim().length() < 20
                    ? null : lyrics.replace("\r", "").trim();
            return result;
        } catch (Throwable e) {
            return null;
        }
    }

    // --------------------------------------------------------------- LRCLIB

    /** несколько попыток подряд — от самой точной к самой широкой */
    /** один кандидат из каталога LRCLIB со всеми полями, по которым его можно проверить */
    private static final class Candidate {
        String artist = "";
        String title = "";
        String lyrics;
        int duration;
        boolean synced;
        int delta = Integer.MAX_VALUE;
    }

    /**
     * Подбор текста в LRCLIB: сначала точный запрос, потом до двух поисков
     * по вариантам названия. Каждый кандидат проходит жёсткие ворота —
     * длительность, название, исполнитель, покрытие текста. Не прошедшие
     * отсеиваются молча, «первый из выдачи» не берётся никогда.
     */
    /** POST JSON; null при любом не-200 или ошибке сети. */
    private static String postUrl(String address, String jsonBody, String bearer) {
        HttpURLConnection connection = null;
        try {
            final URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("User-Agent", UA);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            if (bearer != null) {
                connection.setRequestProperty("Authorization", bearer);
            }
            connection.setDoOutput(true);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(7000);
            try (java.io.OutputStream os = connection.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
            if (connection.getResponseCode() != 200) {
                return null;
            }
            final StringBuilder builder = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"), 8192)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    builder.append(line).append('\n');
                }
            }
            return builder.toString();
        } catch (Throwable e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // ------------------------------------------------------------ Deezer

    private static final String DEEZER_QUERY = "query TrackLyrics($trackId: String!) { track(trackId: $trackId) { lyrics { text synchronizedLines { milliseconds line } synchronizedWordByWordLines { start words { start end word } } } } }";
    private static String deezerToken;
    private static long deezerTokenTime;

    /** Анонимный JWT Deezer (TTL ~минуты): без него pipe не отвечает. */
    private static synchronized String deezerToken(boolean refresh) {
        final long now = System.currentTimeMillis();
        if (!refresh && deezerToken != null && now - deezerTokenTime < 4 * 60 * 1000L) {
            return deezerToken;
        }
        deezerToken = null;
        try {
            final String body = getUrl("https://auth.deezer.com/login/anonymous?jo=p&rto=c&i=c");
            if (!TextUtils.isEmpty(body)) {
                final String token = new JSONObject(body).optString("jwt", null);
                if (!TextUtils.isEmpty(token)) {
                    deezerToken = token;
                    deezerTokenTime = now;
                }
            }
        } catch (Throwable e) {
            log("deezer: токен не получен");
        }
        return deezerToken;
    }

    /**
     * Deezer: каталог с официальными синхронными и пословными текстами.
     * Кандидат проходит те же жёсткие ворота (название/исполнитель/длительность),
     * лучший — по минимальной разнице длительности; пословный текст конвертируется
     * в enhanced LRC, который понимает наш парсер.
     */
    private static String fetchDeezer(String artist, String title, int duration) {
        try {
            final String query = (TextUtils.isEmpty(artist) ? "" : artist + " ") + title;
            final String body = getUrl("https://api.deezer.com/search?q=" + enc(query) + "&limit=10");
            if (TextUtils.isEmpty(body)) {
                return null;
            }
            final JSONArray data = new JSONObject(body).optJSONArray("data");
            String bestId = null;
            int bestDelta = Integer.MAX_VALUE;
            for (int i = 0; data != null && i < data.length(); i++) {
                final JSONObject track = data.optJSONObject(i);
                if (track == null) {
                    continue;
                }
                final JSONObject artistObj = track.optJSONObject("artist");
                final String gotArtist = artistObj == null ? "" : artistObj.optString("name", "");
                String gotTitle = track.optString("title_short", "");
                if (TextUtils.isEmpty(gotTitle)) {
                    gotTitle = track.optString("title", "");
                }
                final int gotDuration = track.optInt("duration", 0);
                final String id = track.optString("id", "");
                if (TextUtils.isEmpty(id)) {
                    continue;
                }
                if (!titleGate(title, gotTitle) || !artistGate(artist, gotArtist) || !durationGate(duration, gotDuration)) {
                    log("deezer: отсев «" + gotArtist + " — " + gotTitle + "»");
                    continue;
                }
                final int delta = duration > 0 && gotDuration > 0 ? Math.abs(duration - gotDuration) : 0;
                if (delta < bestDelta) {
                    bestDelta = delta;
                    bestId = id;
                }
            }
            if (bestId == null) {
                return null;
            }
            final JSONObject request = new JSONObject()
                    .put("operationName", "TrackLyrics")
                    .put("query", DEEZER_QUERY)
                    .put("variables", new JSONObject().put("trackId", bestId));
            String response = deezerPipe(request.toString(), false);
            if (response == null) {
                response = deezerPipe(request.toString(), true); // токен протух за 4 минуты — свежий и повтор
            }
            if (TextUtils.isEmpty(response)) {
                return null;
            }
            final JSONObject root = new JSONObject(response).optJSONObject("data");
            final JSONObject track = root == null ? null : root.optJSONObject("track");
            final JSONObject lyrics = track == null ? null : track.optJSONObject("lyrics");
            if (lyrics == null) {
                return null;
            }
            final String words = deezerWords(lyrics.optJSONArray("synchronizedWordByWordLines"));
            if (words != null) {
                return words;
            }
            final JSONArray synced = lyrics.optJSONArray("synchronizedLines");
            if (synced != null && synced.length() > 0) {
                final StringBuilder out = new StringBuilder();
                for (int i = 0; i < synced.length(); i++) {
                    final JSONObject line = synced.optJSONObject(i);
                    if (line == null) {
                        continue;
                    }
                    final String text = line.optString("line", "").trim();
                    if (text.isEmpty()) {
                        continue;
                    }
                    out.append('[').append(formatLrcTime(Math.max(0, line.optLong("milliseconds")))).append(']').append(text).append('\n');
                }
                if (out.length() > 0) {
                    return out.toString();
                }
            }
            return lyrics.isNull("text") ? null : lyrics.optString("text", null);
        } catch (Throwable e) {
            return null;
        }
    }

    private static String deezerPipe(String jsonBody, boolean refreshToken) {
        final String token = deezerToken(refreshToken);
        if (TextUtils.isEmpty(token)) {
            return null;
        }
        return postUrl("https://pipe.deezer.com/api", jsonBody, "Bearer " + token);
    }

    /** synchronizedWordByWordLines -> enhanced LRC ([mm:ss.xx]<mm:ss.xx>слово ...) */
    private static String deezerWords(JSONArray lines) {
        if (lines == null || lines.length() == 0) {
            return null;
        }
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length(); i++) {
            final JSONObject line = lines.optJSONObject(i);
            final JSONArray words = line == null ? null : line.optJSONArray("words");
            if (words == null) {
                continue;
            }
            final StringBuilder row = new StringBuilder();
            row.append('[').append(formatLrcTime(Math.max(0, line.optLong("start")))).append(']');
            int wordCount = 0;
            for (int j = 0; j < words.length(); j++) {
                final JSONObject word = words.optJSONObject(j);
                if (word == null || word.isNull("word")) {
                    continue;
                }
                final String text = word.optString("word", "").trim();
                if (text.isEmpty()) {
                    continue;
                }
                row.append('<').append(formatLrcTime(Math.max(0, word.optLong("start")))).append('>');
                row.append(text);
                if (j + 1 < words.length()) {
                    row.append(' ');
                }
                wordCount++;
            }
            if (wordCount > 0) {
                out.append(row).append('\n');
            }
        }
        return out.length() == 0 ? null : out.toString();
    }

    // ------------------------------------------------------------ Binimum

    /**
     * Binimum (lrc.red): поиск по каталогу, отдаёт TTML по прямой ссылке.
     * Кандидаты — через те же ворота; предпочтение пословному тексту, затем строчному,
     * внутри типа — ближайшей длительности.
     */
    private static String fetchBinimum(String artist, String title, int duration) {
        if (TextUtils.isEmpty(artist) || TextUtils.isEmpty(title)) {
            return null;
        }
        try {
            final StringBuilder url = new StringBuilder("https://lyrics-api.binimum.org/?track=");
            url.append(enc(title)).append("&artist=").append(enc(artist));
            if (duration > 0) {
                url.append("&duration=").append(duration);
            }
            final String body = getUrl(url.toString());
            if (TextUtils.isEmpty(body)) {
                return null;
            }
            final JSONArray results = new JSONObject(body).optJSONArray("results");
            String wordUrl = null;
            String lineUrl = null;
            int wordDelta = Integer.MAX_VALUE;
            int lineDelta = Integer.MAX_VALUE;
            for (int i = 0; results != null && i < results.length(); i++) {
                final JSONObject result = results.optJSONObject(i);
                if (result == null || result.isNull("lyricsUrl")) {
                    continue;
                }
                final String link = result.optString("lyricsUrl", null);
                if (TextUtils.isEmpty(link) || !link.startsWith("https://")) {
                    continue;
                }
                final String gotArtist = result.optString("artist_name", "");
                final String gotTitle = result.optString("track_name", "");
                final int gotDuration = result.optInt("duration", 0);
                if (!titleGate(title, gotTitle) || !artistGate(artist, gotArtist) || !durationGate(duration, gotDuration)) {
                    log("binimum: отсев «" + gotArtist + " — " + gotTitle + "»");
                    continue;
                }
                final int delta = duration > 0 && gotDuration > 0 ? Math.abs(duration - gotDuration) : 0;
                final String timing = result.optString("timing_type", "");
                if ("word".equalsIgnoreCase(timing)) {
                    if (delta < wordDelta) {
                        wordDelta = delta;
                        wordUrl = link;
                    }
                } else if (delta < lineDelta) {
                    lineDelta = delta;
                    lineUrl = link;
                }
            }
            final String link = wordUrl != null ? wordUrl : lineUrl;
            if (TextUtils.isEmpty(link)) {
                return null;
            }
            final String ttml = getUrl(link);
            return TextUtils.isEmpty(ttml) ? null : ttmlToLrc(ttml);
        } catch (Throwable e) {
            return null;
        }
    }

    // ------------------------------------------------------------ TTML (BetterLyrics)

    /**
     * BetterLyrics отдаёт пословный текст каталога Apple Music в TTML.
     * Источник работает только при явном выборе в настройках: это сторонний
     * агрегатор, и расширять им авто-режим без спроса не будем.
     */
    private static String fetchBetterLyrics(String artist, String title, int duration) {
        if (TextUtils.isEmpty(artist) || TextUtils.isEmpty(title)) {
            return null;
        }
        try {
            final StringBuilder url = new StringBuilder("https://lyrics-api.boidu.dev/getLyrics?s=");
            url.append(enc(title)).append("&a=").append(enc(artist));
            if (duration > 0) {
                url.append("&d=").append(duration);
            }
            final String json = getUrl(url.toString());
            if (TextUtils.isEmpty(json)) {
                return null;
            }
            final JSONObject response = new JSONObject(json);
            if (response.isNull("ttml")) {
                return null;
            }
            return ttmlToLrc(response.optString("ttml"));
        } catch (Throwable e) {
            return null;
        }
    }

    private static final int TTML_MAX_CHARS = 2_000_000;
    private static final int TTML_MAX_LINES = 2000;

    /** TTML -> enhanced LRC ([mm:ss.xx]<mm:ss.xx>слово); внешний DTD не читаем. */
    private static String ttmlToLrc(String ttml) {
        if (TextUtils.isEmpty(ttml) || ttml.length() > TTML_MAX_CHARS) {
            return null;
        }
        try {
            final org.xmlpull.v1.XmlPullParserFactory factory = org.xmlpull.v1.XmlPullParserFactory.newInstance();
            factory.setNamespaceAware(false);
            final org.xmlpull.v1.XmlPullParser parser = factory.newPullParser();
            try {
                parser.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false);
            } catch (Throwable ignore) {
            }
            parser.setInput(new java.io.StringReader(ttml));
            final StringBuilder out = new StringBuilder();
            int event = parser.getEventType();
            int lines = 0;
            while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && lines < TTML_MAX_LINES) {
                if (event == org.xmlpull.v1.XmlPullParser.START_TAG && "p".equalsIgnoreCase(parser.getName())) {
                    final StringBuilder line = readTtmlParagraph(parser);
                    if (line.length() > 0) {
                        out.append(line).append('\n');
                        lines++;
                    }
                }
                event = parser.next();
            }
            return out.length() == 0 ? null : out.toString();
        } catch (Throwable e) {
            return null;
        }
    }

    /** читает один <p> до </p>; парсер на входе стоит на START_TAG параграфа */
    private static StringBuilder readTtmlParagraph(org.xmlpull.v1.XmlPullParser parser) throws Exception {
        long lineTime = parseTtmlTime(parser.getAttributeValue(null, "begin"));
        final StringBuilder line = new StringBuilder();
        final StringBuilder spanText = new StringBuilder();
        long spanTime = -1;
        int spanDepth = 0;
        boolean inSpan = false;
        int event = parser.next();
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG) {
                final String name = parser.getName();
                if ("span".equalsIgnoreCase(name)) {
                    if (!inSpan) {
                        inSpan = true;
                        spanDepth = 1;
                        spanText.setLength(0);
                        spanTime = parseTtmlTime(parser.getAttributeValue(null, "begin"));
                        if (lineTime < 0) {
                            lineTime = spanTime;
                        }
                    } else {
                        spanDepth++;
                    }
                } else if ("br".equalsIgnoreCase(name)) {
                    if (inSpan) {
                        spanText.append(' ');
                    } else {
                        line.append(' ');
                    }
                }
            } else if (event == org.xmlpull.v1.XmlPullParser.TEXT) {
                final String text = parser.getText();
                if (text != null) {
                    final String flat = text.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
                    if (inSpan) {
                        spanText.append(flat);
                    } else {
                        line.append(flat);
                    }
                }
            } else if (event == org.xmlpull.v1.XmlPullParser.END_TAG) {
                final String name = parser.getName();
                if ("span".equalsIgnoreCase(name) && inSpan) {
                    spanDepth--;
                    if (spanDepth <= 0) {
                        inSpan = false;
                        if (spanTime >= 0) {
                            line.append('<').append(formatLrcTime(spanTime)).append('>');
                        }
                        line.append(spanText);
                        spanText.setLength(0);
                        spanTime = -1;
                    }
                } else if ("p".equalsIgnoreCase(name)) {
                    break;
                }
            }
            event = parser.next();
        }
        final String text = line.toString().trim();
        final StringBuilder result = new StringBuilder();
        if (!text.isEmpty() && lineTime >= 0) {
            result.append('[').append(formatLrcTime(lineTime)).append(']');
        }
        result.append(text);
        return result;
    }

    private static long parseTtmlTime(String value) {
        if (TextUtils.isEmpty(value)) {
            return -1;
        }
        final String v = value.trim();
        try {
            if (v.endsWith("ms")) {
                return Math.round(Double.parseDouble(v.substring(0, v.length() - 2)));
            }
            if (v.endsWith("s")) {
                return Math.round(Double.parseDouble(v.substring(0, v.length() - 1)) * 1000.0);
            }
            final String[] parts = v.split(":");
            if (parts.length == 1) {
                return Math.round(Double.parseDouble(parts[0]) * 1000.0);
            }
            if (parts.length == 2) {
                final long min = Long.parseLong(parts[0].trim());
                final double sec = Double.parseDouble(parts[1].trim().replace(',', '.'));
                return min * 60000L + Math.round(sec * 1000.0);
            }
            if (parts.length == 3) {
                final long h = Long.parseLong(parts[0].trim());
                final long m = Long.parseLong(parts[1].trim());
                final double sec = Double.parseDouble(parts[2].trim().replace(',', '.'));
                return h * 3600000L + m * 60000L + Math.round(sec * 1000.0);
            }
        } catch (Throwable ignore) {
        }
        return -1;
    }

    private static String formatLrcTime(long ms) {
        final long cs = Math.max(0, ms) / 10;
        final long min = cs / 6000;
        final long secCs = cs % 6000;
        return String.format(Locale.US, "%02d:%02d.%02d", min, secCs / 100, secCs % 100);
    }

    private static String fetchLrclib(String artist, String title, int duration) {
        final ArrayList<Candidate> candidates = new ArrayList<>();
        int requests = 0;

        // 1. точный запрос — он и должен срабатывать на нормальных треках
        if (!TextUtils.isEmpty(artist)) {
            requests++;
            collectOne(get("/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(title)
                    + (duration > 0 ? "&duration=" + duration : "")), candidates);
        }

        // 1б. тот же точный запрос без хвостовых кредитов в названии —
        // каталожные теги вида «(prod. by X)» LRCLIB в запросах не переваривает
        final String creditlessTitle = stripCredits(title);
        if (!creditlessTitle.equals(title)) {
            requests++;
            collectOne(get("/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(creditlessTitle)
                    + (duration > 0 ? "&duration=" + duration : "")), candidates);
        }

        // 2. до двух поисков по вариантам написания
        final ArrayList<String[]> variants = queryVariants(artist, title);
        for (int a = 0; a < variants.size() && requests < 8; ++a) {
            final String[] variant = variants.get(a);
            if (variant[0].equalsIgnoreCase(artist) && variant[1].equalsIgnoreCase(title)) {
                continue;
            }
            requests++;
            final String query = TextUtils.isEmpty(variant[0])
                    ? "/api/search?track_name=" + enc(variant[1])
                    : "/api/search?artist_name=" + enc(variant[0]) + "&track_name=" + enc(variant[1]);
            collectMany(get(query), candidates);
        }

        log("lrclib: запросов " + requests + ", кандидатов " + candidates.size()
                + " для «" + artist + " — " + title + "» (" + duration + " с)");

        Candidate best = null;
        for (int a = 0; a < candidates.size(); ++a) {
            final Candidate candidate = candidates.get(a);
            final String reason = rejectReason(candidate, artist, title, duration);
            if (reason != null) {
                log("  × " + candidate.artist + " — " + candidate.title
                        + " (" + candidate.duration + " с): " + reason);
                continue;
            }
            candidate.delta = duration > 0 && candidate.duration > 0
                    ? Math.abs(duration - candidate.duration) : 0;
            log("  ✓ " + candidate.artist + " — " + candidate.title
                    + " (" + candidate.duration + " с), Δ=" + candidate.delta
                    + (candidate.synced ? ", с таймингами" : ", без таймингов"));
            if (best == null
                    || candidate.delta < best.delta
                    || (candidate.delta == best.delta && candidate.synced && !best.synced)) {
                best = candidate;
            }
        }
        if (best == null) {
            log("lrclib: подходящих нет — честный «текст не найден»");
            return null;
        }
        log("lrclib: выбран " + best.artist + " — " + best.title + " (Δ=" + best.delta + ")");
        return withLength(best.lyrics, best.duration, duration);
    }

    /** Query aliases remove only presentation noise; remix/live/edit markers remain intact. */
    private static ArrayList<String[]> queryVariants(String artist, String title) {
        final ArrayList<String[]> out = new ArrayList<>();
        addVariant(out, artist, title);
        addVariant(out, artist, stripCredits(title));
        // «Название - Автор» в ID3: каталог ищет по чистому названию
        final String headTitle = headBeforeDash(title);
        if (headTitle != null) {
            addVariant(out, artist, headTitle);
            addVariant(out, "", headTitle);
        }
        addVariant(out, stripFeat(artist), stripCredits(stripPresentationNoise(title)));
        addVariant(out, stripFeat(artist), stripPresentationNoise(title));
        addVariant(out, norm(stripFeat(artist)), norm(stripPresentationNoise(title)));
        // поиск только по названию: кандидат всё равно обязан пройти artistGate,
        // ложных срабатываний это не добавляет, а треки с иным написанием исполнителя находит
        addVariant(out, "", stripPresentationNoise(title));
        addVariant(out, "", title);
        // Транслит: каталоги часто держат русские имена латиницей — тот же запрос
        // другой письменностью; дедуп в addVariant отсекает совпавшие с обычными.
        addVariant(out, transliterate(stripFeat(artist)), transliterate(stripPresentationNoise(title)));
        addVariant(out, "", transliterate(stripPresentationNoise(title)));
        return out;
    }

    private static void addVariant(ArrayList<String[]> list, String artist, String title) {
        if (TextUtils.isEmpty(title)) {
            return;
        }
        final String a = artist == null ? "" : artist.trim();
        final String t = title.trim();
        for (int i = 0; i < list.size(); ++i) {
            if (list.get(i)[0].equalsIgnoreCase(a) && list.get(i)[1].equalsIgnoreCase(t)) {
                return;
            }
        }
        list.add(new String[]{a, t});
    }

    private static String stripFeat(String artist) {
        if (TextUtils.isEmpty(artist)) {
            return "";
        }
        String value = artist;
        // запятая без пробела («зизи,вайсоянг») — тот же разделитель соисполнителей, что «, »
        final String[] marks = new String[]{" feat.", " feat ", " ft.", " ft ", " x ", " & ", ", ", ","};
        for (String mark : marks) {
            final int index = value.toLowerCase(Locale.ROOT).indexOf(mark);
            if (index > 0) {
                value = value.substring(0, index);
            }
        }
        return value.trim();
    }

    private static String stripPresentationNoise(String title) {
        return cleanTitle(title);
    }

    /**
     * Срезать хвостовые скобочные кредиты («(prod. by X)», «(produced by X)»,
     * «(created by X)», «(feat. X)») и бесскобочный суффикс «prod. by X»:
     * каталожные названия их не содержат, а LRCLIB на запросы с ними отдаёт
     * пусто, хотя сам трек в каталоге есть. Используется только для запросов;
     * приём кандидатов прежний (гейты работают по coreTitle и без того).
     */
    private static String stripCredits(String title) {
        if (TextUtils.isEmpty(title)) {
            return title;
        }
        String result = title.trim();
        result = result.replaceAll("(?i)\\s+prod\\.?\\s+by\\s+.+$", "");
        while (true) {
            final int open = Math.max(result.lastIndexOf('('), result.lastIndexOf('['));
            if (open < 0) {
                break;
            }
            final char closeChar = result.charAt(open) == '(' ? ')' : ']';
            final int close = result.indexOf(closeChar, open);
            if (close < 0 || close != result.length() - 1) {
                break;
            }
            if (!isCreditGroup(result.substring(open + 1, close))) {
                break;
            }
            result = result.substring(0, open).trim();
        }
        return result.isEmpty() ? title.trim() : result;
    }

    private static boolean isCreditGroup(String group) {
        final String text = norm(group);
        if (text.isEmpty()) {
            return false;
        }
        for (String token : text.split(" ")) {
            if (token.equals("prod") || token.equals("produced") || token.equals("producer")
                    || token.equals("created") || token.equals("creator") || token.equals("by")
                    || token.equals("feat") || token.equals("ft") || token.equals("featuring")) {
                return true;
            }
        }
        return false;
    }

    /** почему кандидат не подходит; null — подходит */
    private static String rejectReason(Candidate candidate, String artist, String title, int duration) {
        if (TextUtils.isEmpty(candidate.lyrics)) {
            return "нет текста";
        }
        if (!durationGate(duration, candidate.duration)) {
            // полное тождество по названию и исполнителю: несколькосекундная разница
            // рипов текста не опровергает (внутри того же допуска выбирается ближайший)
            final boolean exactIdentity = norm(title).equals(norm(candidate.title))
                    && norm(stripFeat(artist)).equals(norm(stripFeat(candidate.artist)));
            final int diff = Math.abs(duration - candidate.duration);
            if (!(exactIdentity && duration > 0 && candidate.duration > 0 && diff <= Math.max(12, duration * 0.12))) {
                return "длительность расходится на " + diff + " с";
            }
        }
        if ((duration <= 0 || candidate.duration <= 0)
                && (!norm(title).equals(norm(candidate.title)) || !norm(stripFeat(artist)).equals(norm(stripFeat(candidate.artist))))
                && !(titleGate(title, candidate.title) && artistGate(artist, candidate.artist))) {
            return "нет длительности для уверенной проверки совпадения";
        }
        if (!titleGate(title, candidate.title)) {
            return "название не совпало";
        }
        if (!artistGate(artist, candidate.artist)) {
            return "исполнитель не совпал";
        }
        if (!coverageGate(candidate.lyrics, duration)) {
            return "текст не покрывает песню";
        }
        return null;
    }

    private static void collectOne(String json, ArrayList<Candidate> out) {
        if (TextUtils.isEmpty(json)) {
            return;
        }
        try {
            addCandidate(new JSONObject(json), out);
        } catch (Throwable ignore) {
        }
    }

    private static void collectMany(String json, ArrayList<Candidate> out) {
        if (TextUtils.isEmpty(json)) {
            return;
        }
        try {
            final JSONArray array = new JSONArray(json);
            for (int a = 0; a < array.length() && a < 20; ++a) {
                addCandidate(array.optJSONObject(a), out);
            }
        } catch (Throwable ignore) {
        }
    }

    private static void addCandidate(JSONObject record, ArrayList<Candidate> out) {
        if (record == null || record.optBoolean("instrumental", false)) {
            return;
        }
        final String lyrics = lyricsOf(record);
        if (lyrics == null) {
            return;
        }
        final Candidate candidate = new Candidate();
        candidate.artist = record.optString("artistName", "");
        candidate.title = record.optString("trackName", "");
        candidate.duration = record.optInt("duration", 0);
        candidate.lyrics = lyrics;
        candidate.synced = !record.isNull("syncedLyrics");
        for (int a = 0; a < out.size(); ++a) {
            final Candidate other = out.get(a);
            if (other.duration == candidate.duration
                    && other.title.equalsIgnoreCase(candidate.title)
                    && other.artist.equalsIgnoreCase(candidate.artist)) {
                return;   // та же запись из другого запроса
            }
        }
        out.add(candidate);
    }

    // ------------------------------------------------------------ Musixmatch

    private static final String MXM_APP = "web-desktop-app-v1.0";
    private static String mxmToken;
    private static long mxmTokenTime;

    private static String musixmatchToken() {
        final long now = System.currentTimeMillis();
        if (!TextUtils.isEmpty(mxmToken) && now - mxmTokenTime < 12L * 60 * 60 * 1000) {
            return mxmToken;
        }
        final String saved = prefs().getString("mxm_token", null);
        final long savedTime = prefs().getLong("mxm_token_time", 0);
        if (!TextUtils.isEmpty(saved) && now - savedTime < 12L * 60 * 60 * 1000) {
            mxmToken = saved;
            mxmTokenTime = savedTime;
            return mxmToken;
        }
        try {
            final String json = getUrl("https://apic-desktop.musixmatch.com/ws/1.1/token.get?app_id=" + MXM_APP + "&format=json");
            if (TextUtils.isEmpty(json)) {
                return null;
            }
            final JSONObject body = new JSONObject(json).optJSONObject("message");
            final JSONObject inner = body == null ? null : body.optJSONObject("body");
            final String token = inner == null ? null : inner.optString("user_token", null);
            if (TextUtils.isEmpty(token) || "UpgradeOnlyUpgradeOnlyUpgradeOnlyUpgradeOnly".equals(token)) {
                return null;
            }
            mxmToken = token;
            mxmTokenTime = now;
            prefs().edit().putString("mxm_token", token).putLong("mxm_token_time", now).apply();
            return token;
        } catch (Throwable e) {
            return null;
        }
    }

    /** официальные синхронизированные тексты от лейблов */
    private static String fetchMusixmatch(String artist, String title, int duration) {
        try {
            final String token = musixmatchToken();
            if (TextUtils.isEmpty(token)) {
                return null;
            }
            final StringBuilder url = new StringBuilder("https://apic-desktop.musixmatch.com/ws/1.1/macro.subtitles.get?format=json&namespace=lyrics_richsynched&subtitle_format=lrc&app_id=")
                    .append(MXM_APP).append("&usertoken=").append(enc(token))
                    .append("&q_track=").append(enc(title));
            if (!TextUtils.isEmpty(artist)) {
                url.append("&q_artist=").append(enc(artist));
            }
            if (duration > 0) {
                url.append("&q_duration=").append(duration).append("&f_subtitle_length=").append(duration);
            }
            final String json = getUrl(url.toString());
            if (TextUtils.isEmpty(json)) {
                return null;
            }
            final JSONObject root = new JSONObject(json).optJSONObject("message");
            final JSONObject body = root == null ? null : root.optJSONObject("body");
            final JSONObject macro = body == null ? null : body.optJSONObject("macro_calls");
            if (macro == null) {
                return null;
            }
            if (!musixmatchMatches(macro, artist, title, duration)) {
                return null;
            }
            final JSONObject subtitles = macro.optJSONObject("track.subtitles.get");
            if (subtitles != null) {
                final JSONObject message = subtitles.optJSONObject("message");
                final JSONObject inner = message == null ? null : message.optJSONObject("body");
                final JSONArray list = inner == null ? null : inner.optJSONArray("subtitle_list");
                if (list != null && list.length() > 0) {
                    final JSONObject item = list.optJSONObject(0);
                    final JSONObject subtitle = item == null ? null : item.optJSONObject("subtitle");
                    final String text = subtitle == null ? null : subtitle.optString("subtitle_body", null);
                    if (!TextUtils.isEmpty(text) && text.trim().length() > 10) {
                        final int length = subtitle.optInt("subtitle_length", 0);
                        return withLength(text.replace("\r", "").trim(), length, duration);
                    }
                }
            }
            final JSONObject plainCall = macro.optJSONObject("track.lyrics.get");
            if (plainCall != null) {
                final JSONObject message = plainCall.optJSONObject("message");
                final JSONObject inner = message == null ? null : message.optJSONObject("body");
                final JSONObject lyrics = inner == null ? null : inner.optJSONObject("lyrics");
                final String text = lyrics == null ? null : lyrics.optString("lyrics_body", null);
                if (!TextUtils.isEmpty(text) && text.trim().length() > 20) {
                    return text.replace("\r", "").replace("******* This Lyrics is NOT for Commercial use *******", "").trim();
                }
            }
            return null;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Musixmatch на непонятный запрос честно отвечает «вот похожая песня».
     * Поэтому смотрим, какой трек он нашёл, и сверяем его теми же воротами,
     * что и каталог LRCLIB: название, исполнитель, длительность.
     */
    private static boolean musixmatchMatches(JSONObject macro, String artist, String title, int duration) {
        try {
            final JSONObject call = macro.optJSONObject("matcher.track.get") != null
                    ? macro.optJSONObject("matcher.track.get")
                    : macro.optJSONObject("track.get");
            if (call == null) {
                log("musixmatch: отсев — ответ без описания трека");
                return false;
            }
            final JSONObject message = call.optJSONObject("message");
            final JSONObject body = message == null ? null : message.optJSONObject("body");
            final JSONObject track = body == null ? null : body.optJSONObject("track");
            if (track == null) {
                log("musixmatch: отсев — ответ без описания трека");
                return false;
            }
            final String gotTitle = track.optString("track_name", "");
            final String gotArtist = track.optString("artist_name", "");
            final int gotLength = track.optInt("track_length", 0);
            if (!titleGate(title, gotTitle)) {
                log("musixmatch: отсев — название «" + gotTitle + "» не то");
                return false;
            }
            if (!artistGate(artist, gotArtist)) {
                log("musixmatch: отсев — исполнитель «" + gotArtist + "» не тот");
                return false;
            }
            if (!durationGate(duration, gotLength)) {
                log("musixmatch: отсев — длительность " + gotLength + " с не совпадает с " + duration + " с");
                return false;
            }
            if ((duration <= 0 || gotLength <= 0)
                    && (!norm(title).equals(norm(gotTitle)) || !norm(stripFeat(artist)).equals(norm(stripFeat(gotArtist))))) {
                log("musixmatch: отсев — для записи без длительности требуется точное совпадение");
                return false;
            }
            log("musixmatch: подходит «" + gotArtist + " — " + gotTitle + "»");
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- Genius

    /** тексты от пользователей Genius: таймкодов нет, зато есть почти всё */
    private static String fetchGenius(String artist, String title) {
        try {
            // Запасной запрос только по названию: композиция artist+title иногда не находит
            // (лишний feat., транслитерация), а гейты ниже те же — ложных текстов не прибавляется.
            final ArrayList<String> queries = new ArrayList<>();
            final String fullQuery = (TextUtils.isEmpty(artist) ? "" : artist + " ") + title;
            queries.add(fullQuery);
            final String coreQuery = stripParenGroups(title).trim();
            if (!coreQuery.equalsIgnoreCase(title) && !coreQuery.isEmpty()) {
                queries.add((TextUtils.isEmpty(artist) ? "" : artist + " ") + coreQuery);
            }
            final String headQuery = headBeforeDash(title);
            if (headQuery != null && !TextUtils.isEmpty(artist)) {
                queries.add(artist + " " + headQuery);
            }
            // Транслит: Genius часто держит русские имена латиницей — запрос другой
            // письменностью находит то, что кириллический запрос теряет.
            final String latinQuery = (transliterate(artist) + " " + transliterate(title)).trim();
            if (!latinQuery.isEmpty() && !latinQuery.equalsIgnoreCase(fullQuery)) {
                queries.add(latinQuery);
            }
            if (!TextUtils.isEmpty(artist)) {
                queries.add(title);
            }
            for (String query : queries) {
                final String path = geniusHitPath(query, artist, title);
                if (path == null) {
                    continue;
                }
                final String html = getUrl(path);
                final String lyrics = html == null ? null : geniusLyrics(html);
                if (!TextUtils.isEmpty(lyrics)) {
                    return lyrics;
                }
            }
            return null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Первый хит секции song, прошедший те же гейты названия и исполнителя; null — нет такого. */
    private static String geniusHitPath(String query, String artist, String title) {
        try {
            final String json = getUrl("https://genius.com/api/search/multi?q=" + enc(query));
            if (TextUtils.isEmpty(json)) {
                return null;
            }
            final JSONObject response = new JSONObject(json).optJSONObject("response");
            final JSONArray sections = response == null ? null : response.optJSONArray("sections");
            if (sections == null) {
                return null;
            }
            for (int a = 0; a < sections.length(); ++a) {
                final JSONObject section = sections.optJSONObject(a);
                if (section == null || !"song".equals(section.optString("type"))) {
                    continue;
                }
                final JSONArray hits = section.optJSONArray("hits");
                for (int b = 0; hits != null && b < hits.length() && b < 5; ++b) {
                    final JSONObject hit = hits.optJSONObject(b);
                    final JSONObject result = hit == null ? null : hit.optJSONObject("result");
                    if (result == null) {
                        continue;
                    }
                    final String url = result.optString("url", null);
                    final org.json.JSONObject primary = result.optJSONObject("primary_artist");
                    final String gotArtist = primary == null ? "" : primary.optString("name", "");
                    final String gotTitle = result.optString("title", "");
                    if (TextUtils.isEmpty(url)) {
                        continue;
                    }
                    if (!titleGate(title, gotTitle)) {
                        log("genius: отсев — название «" + gotTitle + "» не то");
                        continue;
                    }
                    if (!artistGate(artist, gotArtist)) {
                        log("genius: отсев — исполнитель «" + gotArtist + "» не тот");
                        continue;
                    }
                    log("genius: подходит «" + gotArtist + " — " + gotTitle + "»");
                    return url;
                }
            }
            return null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** выдираем текст из блоков data-lyrics-container страницы Genius */
    private static String geniusLyrics(String html) {
        try {
            final StringBuilder out = new StringBuilder();
            int from = 0;
            while (true) {
                final int start = html.indexOf("data-lyrics-container", from);
                if (start < 0) {
                    break;
                }
                final int open = html.indexOf('>', start);
                if (open < 0) {
                    break;
                }
                // вложенные div внутри контейнера (аннотации) — закрытие ищем по глубине,
                // иначе первый </div> обрезал текст на полуслове
                int depth = 1;
                int cursor = open + 1;
                int close = -1;
                while (cursor < html.length()) {
                    final int nextOpen = html.indexOf("<div", cursor);
                    final int nextClose = html.indexOf("</div>", cursor);
                    if (nextClose < 0) {
                        break;
                    }
                    if (nextOpen >= 0 && nextOpen < nextClose) {
                        depth++;
                        cursor = nextOpen + 4;
                    } else {
                        depth--;
                        if (depth == 0) {
                            close = nextClose;
                            break;
                        }
                        cursor = nextClose + 6;
                    }
                }
                if (close < 0) {
                    break;
                }
                out.append(html, open + 1, close).append('\n');
                from = close + 6;
            }
            if (out.length() == 0) {
                return geniusJsonLyrics(html);
            }
            String text = out.toString();
            text = text.replaceAll("(?i)<br\\s*/?>", "\n");
            text = text.replaceAll("(?s)<[^>]+>", "");
            text = text.replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'")
                    .replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ");
            text = text.replaceAll("\\n{3,}", "\n\n").trim();
            return text.length() < 30 ? geniusJsonLyrics(html) : text;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Запасной путь Genius: если разметка перестала отдавать контейнеры,
     * текст песни всё равно лежит во встроенном JSON страницы (body.plain).
     * Идентичность трека уже проверена гейтами хита в поиске — здесь выбираем
     * самый длинный plain-блок, похожий на текст песни, а не на описание.
     */
    private static String geniusJsonLyrics(String html) {
        try {
            String best = null;
            int from = 0;
            while (true) {
                final int idx = html.indexOf("\"plain\":\"", from);
                if (idx < 0) {
                    break;
                }
                int cursor = idx + 9;
                final StringBuilder value = new StringBuilder();
                boolean closed = false;
                while (cursor < html.length() && value.length() <= 200_000) {
                    final char c = html.charAt(cursor);
                    if (c == '\\' && cursor + 1 < html.length()) {
                        final char next = html.charAt(cursor + 1);
                        if (next == 'n') {
                            value.append('\n');
                            cursor += 2;
                        } else if (next == 'u' && cursor + 5 < html.length()) {
                            try {
                                value.append((char) Integer.parseInt(html.substring(cursor + 2, cursor + 6), 16));
                            } catch (Throwable ignore) {
                            }
                            cursor += 6;
                        } else if (next == 't') {
                            value.append(' ');
                            cursor += 2;
                        } else {
                            value.append(next);
                            cursor += 2;
                        }
                    } else if (c == '"') {
                        closed = true;
                        break;
                    } else if (c == '\n') {
                        break;
                    } else {
                        value.append(c);
                        cursor++;
                    }
                }
                from = Math.max(cursor, idx + 1);
                if (!closed || value.length() < 400) {
                    continue;
                }
                final String text = value.toString().trim();
                int lines = 0;
                for (String line : text.split("\n")) {
                    if (!line.trim().isEmpty()) {
                        lines++;
                    }
                }
                if (lines >= 10 && (best == null || text.length() > best.length())) {
                    best = text;
                }
            }
            return best;
        } catch (Throwable e) {
            return null;
        }
    }

    private static String enc(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8").replace("+", "%20");
        } catch (Throwable e) {
            return "";
        }
    }

    private static String get(String path) {
        return getUrl("https://lrclib.net" + path);
    }

    private static String getUrl(String address) {
        HttpURLConnection connection = null;
        try {
            final URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            final String host = url.getHost() == null ? "" : url.getHost();
            if (host.contains("musixmatch") || host.contains("genius") || host.contains("deezer") || host.contains("lrc.red")) {
                // этим сайтам нужен обычный браузерный агент, иначе они молчат
                connection.setRequestProperty("User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36");
                connection.setRequestProperty("Accept", "application/json, text/html;q=0.9,*/*;q=0.8");
                if (host.contains("musixmatch")) {
                    connection.setRequestProperty("Cookie", "x-mxm-token-guid=");
                }
            } else {
                connection.setRequestProperty("User-Agent", UA);
                connection.setRequestProperty("Accept", "application/json");
            }
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setInstanceFollowRedirects(true);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(7000);
            final int code = connection.getResponseCode();
            if (code != 200) {
                return null;
            }
            final InputStream stream = connection.getInputStream();
            final BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"), 8192);
            final StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line).append('\n');
                if (builder.length() > 4_000_000) {
                    break;
                }
            }
            reader.close();
            return builder.toString();
        } catch (Throwable e) {
            return null;
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    /**
     * Запоминаем, под какую длительность написаны таймкоды.
     * Для ускоренных и замедленных версий это единственный способ попасть в такт.
     */
    private static String withLength(String raw, int catalogSeconds, int fileSeconds) {
        if (TextUtils.isEmpty(raw) || catalogSeconds <= 0 || raw.contains("[length:")) {
            return raw;
        }
        // Длительность из каталога подставляем, только если она сходится с
        // файлом: расхождение больше пары процентов означает другую версию
        // записи, а масштаб по чужой длине уводит текст от голоса всё
        // дальше к концу трека. Без [length:] таймкоды остаются как есть.
        if (fileSeconds > 0 && Math.abs(catalogSeconds - fileSeconds) > Math.max(3, fileSeconds * 0.02)) {
            return raw;
        }
        return String.format(Locale.US, "[length:%02d:%02d.00]%n", catalogSeconds / 60, catalogSeconds % 60) + raw;
    }

    private static String lyricsOf(JSONObject record) {
        if (record == null || record.optBoolean("instrumental", false)) {
            return null;
        }
        final String synced = record.isNull("syncedLyrics") ? null : record.optString("syncedLyrics", null);
        if (!TextUtils.isEmpty(synced) && synced.trim().length() > 2) {
            return synced;
        }
        final String plain = record.isNull("plainLyrics") ? null : record.optString("plainLyrics", null);
        if (!TextUtils.isEmpty(plain) && plain.trim().length() > 2) {
            return plain;
        }
        return null;
    }

    // ------------------------------------------------------------------ разбор

    /** разбор текста: понимает LRC-таймкоды, пустые строки превращает в паузы */
    public static ArrayList<Line> parse(String raw) {
        final ArrayList<Line> result = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) {
            return result;
        }
        final long tagOffset = offsetOf(raw);
        final String[] parts = raw.replace("\r", "").split("\n");
        for (String part : parts) {
            String line = part;
            if (isMetaLine(line)) {
                continue;
            }
            final ArrayList<Long> times = new ArrayList<>();
            while (true) {
                final String trimmed = line.trim();
                if (trimmed.length() < 3 || trimmed.charAt(0) != '[') {
                    line = trimmed;
                    break;
                }
                final int end = trimmed.indexOf(']');
                if (end < 0) {
                    line = trimmed;
                    break;
                }
                final long time = parseTime(trimmed.substring(1, end));
                if (time < 0) {
                    line = trimmed;
                    break;
                }
                times.add(time);
                line = trimmed.substring(end + 1);
            }
            // enhanced LRC: внутри строки встречаются пословные метки <00:12.34>
            final ArrayList<Long> wordTimes = new ArrayList<>();
            final ArrayList<Integer> wordChars = new ArrayList<>();
            final StringBuilder clean = new StringBuilder();
            for (int i = 0; i < line.length(); ) {
                final char c = line.charAt(i);
                if (c == '<') {
                    final int close = line.indexOf('>', i);
                    if (close > i) {
                        final long wordTime = parseTime(line.substring(i + 1, close));
                        if (wordTime >= 0) {
                            int at = clean.length();
                            while (at > 0 && clean.charAt(at - 1) == ' ') {
                                at--;
                            }
                            wordTimes.add(wordTime);
                            wordChars.add(Math.min(at, clean.length()));
                            i = close + 1;
                            continue;
                        }
                    }
                }
                clean.append(c);
                i++;
            }
            final String text = clean.toString().trim();
            long[] wt = null;
            int[] wc = null;
            if (wordTimes.size() > 1) {
                wt = new long[wordTimes.size()];
                wc = new int[wordTimes.size()];
                for (int i = 0; i < wordTimes.size(); ++i) {
                    wt[i] = wordTimes.get(i);
                    wc[i] = Math.max(0, Math.min(text.length(), wordChars.get(i)));
                }
            }
            if (times.isEmpty()) {
                if (!TextUtils.isEmpty(text)) {
                    result.add(new Line(wt != null ? wt[0] : -1, text, wt, wc));
                }
            } else {
                for (long time : times) {
                    result.add(new Line(time, text, wt, wc));
                }
            }
        }
        boolean timed = false;
        for (Line line : result) {
            if (line.time >= 0) {
                timed = true;
                break;
            }
        }
        if (timed && tagOffset != 0) {
            // [offset:] в самом файле — смещение всех строк
            for (int a = 0; a < result.size(); ++a) {
                final Line line = result.get(a);
                if (line.time < 0) {
                    continue;
                }
                long[] shifted = null;
                if (line.wordTimes != null) {
                    shifted = new long[line.wordTimes.length];
                    for (int b = 0; b < shifted.length; ++b) {
                        shifted[b] = Math.max(0, line.wordTimes[b] - tagOffset);
                    }
                }
                result.set(a, new Line(Math.max(0, line.time - tagOffset), line.text, shifted, line.wordChars));
            }
        }
        if (timed) {
            Collections.sort(result, (a, b) -> Long.compare(a.time, b.time));
            // пустые строки в конце только мешают
            while (!result.isEmpty() && TextUtils.isEmpty(result.get(result.size() - 1).text)) {
                result.remove(result.size() - 1);
            }
        }
        return result;
    }

    /** «01:23.45» или «01:23» → миллисекунды, -1 если это не таймкод */
    private static long parseTime(String value) {
        if (TextUtils.isEmpty(value)) {
            return -1;
        }
        final int colon = value.indexOf(':');
        if (colon <= 0) {
            return -1;
        }
        try {
            final int minutes = Integer.parseInt(value.substring(0, colon).trim());
            final String rest = value.substring(colon + 1).trim().replace(',', '.');
            final double seconds = Double.parseDouble(rest);
            if (minutes < 0 || seconds < 0) {
                return -1;
            }
            return (long) (minutes * 60_000L + seconds * 1000.0);
        } catch (Throwable e) {
            return -1;
        }
    }

    /** служебные строки LRC: [ar:], [ti:], [length:], [offset:] и прочее */
    private static boolean isMetaLine(String line) {
        final String trimmed = line == null ? "" : line.trim();
        if (trimmed.length() < 4 || trimmed.charAt(0) != '[') {
            return false;
        }
        final int close = trimmed.indexOf(']');
        if (close < 0 || close != trimmed.length() - 1) {
            return false;
        }
        final int colon = trimmed.indexOf(':');
        if (colon <= 1 || colon > close) {
            return false;
        }
        final String name = trimmed.substring(1, colon).toLowerCase(Locale.ROOT);
        switch (name) {
            case "ar": case "ti": case "al": case "au": case "by": case "re": case "ve":
            case "length": case "offset": case "tool": case "id": case "#":
                return true;
            default:
                return false;
        }
    }

    /** длительность, под которую написаны таймкоды, мс (0 — неизвестно) */
    public static long lengthOf(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return 0;
        }
        final int start = raw.indexOf("[length:");
        if (start < 0) {
            return 0;
        }
        final int end = raw.indexOf(']', start);
        if (end < 0) {
            return 0;
        }
        final long value = parseTime(raw.substring(start + 8, end));
        return value < 0 ? 0 : value;
    }

    /** [offset:+250] — сдвиг в миллисекундах прямо из файла */
    public static long offsetOf(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return 0;
        }
        final int start = raw.indexOf("[offset:");
        if (start < 0) {
            return 0;
        }
        final int end = raw.indexOf(']', start);
        if (end < 0) {
            return 0;
        }
        try {
            return Long.parseLong(raw.substring(start + 8, end).trim().replace("+", ""));
        } catch (Throwable e) {
            return 0;
        }
    }

    public static boolean hasTimings(List<Line> lines) {
        if (lines == null) {
            return false;
        }
        for (Line line : lines) {
            if (line.time >= 0) {
                return true;
            }
        }
        return false;
    }
}
