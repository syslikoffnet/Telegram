package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;

/**
 * Pengram: очередь внешних переводов чата без Premium.
 *
 * Провайдеры — неофициальные эндпоинты Google Translate (client=gtx, через
 * существующий {@link org.telegram.ui.Components.TranslateAlert2#alternativeTranslate})
 * и Yandex Translate (srv=android, без ключа): поверх любого — последовательная
 * очередь с минимальным интервалом между запросами, кэш, один повтор при лимите
 * (429) и отмена по поколению (глобальная и по диалогу).
 *
 * Текст сообщений уходит третьей стороне (серверы выбранного провайдера). Секретные чаты сюда не
 * допускаются: {@link #isEnabledForDialog(long)} возвращает false для
 * зашифрованных диалогов, вызывающий код обязан это учитывать.
 */
public class PengramChatTranslator {

    public interface TranslationCallback<T> {
        void onResult(T result, boolean rateLimit, boolean cancelled);
    }

    private static final int CACHE_LIMIT = 256;
    private static final int CACHE_TEXT_LIMIT = 4096;
    private static final long MIN_REQUEST_INTERVAL_MS = 150;
    private static final long RETRY_DELAY_MS = 1000;
    private static final int RICH_LEAF_LIMIT = 300;
    private static final int RICH_CHARS_LIMIT = 60000;

    private static final HashMap<Integer, PengramChatTranslator> instances = new HashMap<>();

    public static PengramChatTranslator getInstance(int account) {
        synchronized (instances) {
            PengramChatTranslator instance = instances.get(account);
            if (instance == null) {
                instances.put(account, instance = new PengramChatTranslator(account));
            }
            return instance;
        }
    }

    public static boolean isEnabled() {
        return PengramConfig.getExternalTranslator() != PengramConfig.EXTERNAL_TRANSLATOR_TELEGRAM;
    }

    private static String cacheKeyFor(String fromLng, String toLng, String text) {
        return PengramConfig.getExternalTranslator() + "|" + fromLng + "|" + toLng + "|" + text;
    }

    /** Внешний переводчик разрешён только для этого диалога: включённая настройка и не секретный чат. */
    public static boolean isEnabledForDialog(long dialogId) {
        return isEnabled() && !DialogObject.isEncryptedDialog(dialogId);
    }

    private static class Request {
        String text;
        String fromLng;
        String toLng;
        long dialogId;
        int generation;
        int dialogGeneration;
        int attempts;
        long notBefore;
        TranslationCallback<String> done;
    }

    private final int accountNum;
    private final Object lock = new Object();
    private final ArrayList<Request> queue = new ArrayList<>();
    private final LinkedHashMap<String, String> cache = new LinkedHashMap<String, String>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
            return size() > CACHE_LIMIT;
        }
    };
    private final HashMap<Long, Integer> dialogGenerations = new HashMap<>();
    private final Runnable pumpRunnable = () -> pump();
    private boolean pumping;
    private boolean pumpScheduled;
    private long lastRequestAt;
    private int generation;

    private PengramChatTranslator(int accountNum) {
        this.accountNum = accountNum;
    }

    /** Перевести одну строку. fromLng == null — язык определит провайдер. */
    public void translate(String text, String fromLng, String toLng, long dialogId, TranslationCallback<String> done) {
        if (TextUtils.isEmpty(text)) {
            if (done != null) {
                done.onResult(text, false, false);
            }
            return;
        }
        final String cacheKey = fromLng != null ? cacheKeyFor(fromLng, toLng, text) : null;
        if (cacheKey != null && text.length() <= CACHE_TEXT_LIMIT) {
            String cached;
            synchronized (lock) {
                cached = cache.get(cacheKey);
            }
            if (cached != null) {
                if (done != null) {
                    done.onResult(cached, false, false);
                }
                return;
            }
        }
        final Request request = new Request();
        request.text = text;
        request.fromLng = fromLng;
        request.toLng = toLng;
        request.dialogId = dialogId;
        request.done = done;
        synchronized (lock) {
            request.generation = generation;
            request.dialogGeneration = dialogGenerationLocked(dialogId);
            queue.add(request);
        }
        pump();
    }

    /** Перевести список строк по порядку; любая ошибка — общий null (вызывающий код уйдёт на запасной путь). */
    public void translateStrings(ArrayList<String> texts, String fromLng, String toLng, long dialogId, TranslationCallback<ArrayList<String>> done) {
        if (texts == null || texts.isEmpty()) {
            if (done != null) {
                done.onResult(texts == null ? new ArrayList<>() : texts, false, false);
            }
            return;
        }
        final ArrayList<String> results = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            results.add(null);
        }
        final boolean[] failed = new boolean[1];
        final boolean[] rateLimited = new boolean[1];
        final boolean[] cancelled = new boolean[1];
        final int[] remaining = new int[]{texts.size()};
        for (int i = 0; i < texts.size(); i++) {
            final int index = i;
            translate(texts.get(i), fromLng, toLng, dialogId, (result, rateLimit, isCancelled) -> {
                if (isCancelled) {
                    cancelled[0] = true;
                } else if (result != null) {
                    results.set(index, result);
                } else {
                    failed[0] = true;
                    if (rateLimit) {
                        rateLimited[0] = true;
                    }
                }
                if (--remaining[0] > 0) {
                    return;
                }
                if (done == null) {
                    return;
                }
                if (cancelled[0]) {
                    done.onResult(null, false, true);
                } else if (failed[0]) {
                    done.onResult(null, rateLimited[0], false);
                } else {
                    done.onResult(results, false, false);
                }
            });
        }
    }

    /**
     * Перевод с форматированием: защищённые диапазоны (ссылки, упоминания, код и т.п.)
     * остаются как есть, остальные части переводятся; entity переставляются по
     * карте границ сегментов. Границы entity внутри переведённой части не
     * восстанавливаются — такие entity отбрасываются, текст при этом сохраняется.
     */
    public void translateFormatted(TLRPC.TL_textWithEntities source, String fromLng, String toLng, long dialogId, TranslationCallback<TLRPC.TL_textWithEntities> done) {
        if (source == null || TextUtils.isEmpty(source.text)) {
            if (done != null) {
                done.onResult(source, false, false);
            }
            return;
        }
        final String text = source.text;
        final ArrayList<TLRPC.MessageEntity> entities = source.entities;
        if (entities == null || entities.isEmpty()) {
            translate(text, fromLng, toLng, dialogId, (result, rateLimit, cancelled) -> {
                if (done == null) {
                    return;
                }
                if (result == null) {
                    done.onResult(null, rateLimit, cancelled);
                    return;
                }
                final TLRPC.TL_textWithEntities translated = new TLRPC.TL_textWithEntities();
                translated.text = result;
                done.onResult(translated, false, false);
            });
            return;
        }

        // защищённые диапазоны: ссылки, адреса, упоминания, команды, код — не переводим
        final ArrayList<int[]> protectedSpans = new ArrayList<>();
        for (TLRPC.MessageEntity entity : entities) {
            if (entity == null || !isProtectedEntity(entity)) {
                continue;
            }
            final int start = Math.max(0, entity.offset);
            final int end = Math.min(text.length(), entity.offset + entity.length);
            if (end > start) {
                protectedSpans.add(new int[]{start, end});
            }
        }
        protectedSpans.sort(Comparator.comparingInt(a -> a[0]));
        final ArrayList<int[]> merged = new ArrayList<>();
        for (int[] span : protectedSpans) {
            if (!merged.isEmpty() && span[0] <= merged.get(merged.size() - 1)[1]) {
                final int[] last = merged.get(merged.size() - 1);
                last[1] = Math.max(last[1], span[1]);
            } else {
                merged.add(new int[]{span[0], span[1]});
            }
        }

        // сегменты: чередование переводимых кусков и защищённых
        final ArrayList<int[]> segments = new ArrayList<>(); // {oldStart, oldEnd, verbatim?1:0}
        final ArrayList<String> gaps = new ArrayList<>();
        final ArrayList<Integer> gapSegmentIndexes = new ArrayList<>();
        int pos = 0;
        for (int[] span : merged) {
            if (span[0] > pos) {
                gapSegmentIndexes.add(segments.size());
                segments.add(new int[]{pos, span[0], 0});
                gaps.add(text.substring(pos, span[0]));
            }
            segments.add(new int[]{span[0], span[1], 1});
            pos = span[1];
        }
        if (pos < text.length()) {
            gapSegmentIndexes.add(segments.size());
            segments.add(new int[]{pos, text.length(), 0});
            gaps.add(text.substring(pos));
        }

        final ArrayList<String> translatedGaps = new ArrayList<>(gaps.size());
        final ArrayList<String> textsToTranslate = new ArrayList<>();
        for (String gap : gaps) {
            if (TextUtils.isEmpty(gap.trim())) {
                translatedGaps.add(gap);
            } else {
                translatedGaps.add(null);
                textsToTranslate.add(gap);
            }
        }
        final Runnable rebuild = () -> {
            final StringBuilder builder = new StringBuilder();
            final int segmentsCount = segments.size();
            final int[] newStarts = new int[segmentsCount];
            final int[] newEnds = new int[segmentsCount];
            for (int s = 0; s < segmentsCount; s++) {
                final int[] segment = segments.get(s);
                newStarts[s] = builder.length();
                if (segment[2] == 1) {
                    builder.append(text, segment[0], segment[1]);
                } else {
                    int gapPos = -1;
                    for (int g = 0; g < gapSegmentIndexes.size(); g++) {
                        if (gapSegmentIndexes.get(g) == s) {
                            gapPos = g;
                            break;
                        }
                    }
                    final String piece = gapPos >= 0 ? translatedGaps.get(gapPos) : text.substring(segment[0], segment[1]);
                    builder.append(piece != null ? piece : text.substring(segment[0], segment[1]));
                }
                newEnds[s] = builder.length();
            }
            final TLRPC.TL_textWithEntities translated = new TLRPC.TL_textWithEntities();
            translated.text = builder.toString();
            final ArrayList<TLRPC.MessageEntity> newEntities = new ArrayList<>();
            for (TLRPC.MessageEntity entity : entities) {
                if (entity == null) {
                    continue;
                }
                final Integer newOffset = mapSegmentPos(segments, newStarts, newEnds, entity.offset);
                final Integer newEnd = mapSegmentPos(segments, newStarts, newEnds, entity.offset + entity.length);
                if (newOffset == null || newEnd == null || newEnd <= newOffset) {
                    continue;
                }
                final TLRPC.MessageEntity copy = cloneEntity(entity);
                if (copy == null) {
                    continue;
                }
                copy.offset = newOffset;
                copy.length = newEnd - newOffset;
                newEntities.add(copy);
            }
            translated.entities = newEntities.isEmpty() ? null : newEntities;
            if (done != null) {
                done.onResult(translated, false, false);
            }
        };

        if (textsToTranslate.isEmpty()) {
            rebuild.run();
            return;
        }
        translateStrings(textsToTranslate, fromLng, toLng, dialogId, (results, rateLimit, cancelled) -> {
            if (done == null) {
                return;
            }
            if (results == null) {
                done.onResult(null, rateLimit, cancelled);
                return;
            }
            int resultIndex = 0;
            for (int i = 0; i < translatedGaps.size(); i++) {
                if (translatedGaps.get(i) == null) {
                    translatedGaps.set(i, results.get(resultIndex++));
                }
            }
            rebuild.run();
        });
    }

    /** Перевод rich-сообщения: структура и форматирование сохраняются, переводятся только текстовые листья. */
    public void translateRichMessage(TL_iv.RichMessage rich, String fromLng, String toLng, long dialogId, TranslationCallback<TL_iv.RichMessage> done) {
        if (rich == null) {
            if (done != null) {
                done.onResult(null, false, false);
            }
            return;
        }
        final TL_iv.RichMessage copy;
        try {
            final NativeByteBuffer buffer = new NativeByteBuffer(rich.getObjectSize());
            rich.serializeToStream(buffer);
            buffer.reuse();
            copy = TL_iv.RichMessage.TLdeserialize(buffer, buffer.readInt32(false), false);
            buffer.reuse();
        } catch (Throwable e) {
            FileLog.e(e);
            if (done != null) {
                done.onResult(null, false, false);
            }
            return;
        }
        if (copy == null) {
            if (done != null) {
                done.onResult(null, false, false);
            }
            return;
        }
        final ArrayList<TL_iv.textPlain> leaves = new ArrayList<>();
        collectRichLeavesInBlocks(copy.blocks, leaves);
        if (leaves.isEmpty()) {
            if (done != null) {
                done.onResult(copy, false, false);
            }
            return;
        }
        final ArrayList<String> texts = new ArrayList<>(leaves.size());
        int totalChars = 0;
        for (TL_iv.textPlain leaf : leaves) {
            texts.add(leaf.text != null ? leaf.text : "");
            totalChars += leaf.text != null ? leaf.text.length() : 0;
        }
        if (leaves.size() > RICH_LEAF_LIMIT || totalChars > RICH_CHARS_LIMIT) {
            if (done != null) {
                done.onResult(null, false, false);
            }
            return;
        }
        translateStrings(texts, fromLng, toLng, dialogId, (results, rateLimit, cancelled) -> {
            if (done == null) {
                return;
            }
            if (results == null) {
                done.onResult(null, rateLimit, cancelled);
                return;
            }
            for (int i = 0; i < leaves.size(); i++) {
                leaves.get(i).text = results.get(i);
            }
            done.onResult(copy, false, false);
        });
    }

    /** Отменить все ожидающие и выполняющиеся запросы (настройка выключена, выход). */
    public void cancelAll() {
        final ArrayList<Request> drained;
        synchronized (lock) {
            generation++;
            drained = new ArrayList<>(queue);
            queue.clear();
        }
        for (Request request : drained) {
            finish(request, null, false, true);
        }
    }

    /** Отменить запросы одного диалога (пользователь вышел из чата). */
    public void cancelForDialog(long dialogId) {
        if (dialogId == 0) {
            return;
        }
        final ArrayList<Request> drained = new ArrayList<>();
        synchronized (lock) {
            final int gen = dialogGenerationLocked(dialogId) + 1;
            dialogGenerations.put(dialogId, gen);
            for (int i = queue.size() - 1; i >= 0; i--) {
                if (queue.get(i).dialogId == dialogId) {
                    drained.add(queue.remove(i));
                }
            }
        }
        for (Request request : drained) {
            finish(request, null, false, true);
        }
    }

    private int dialogGenerationLocked(long dialogId) {
        final Integer gen = dialogGenerations.get(dialogId);
        return gen != null ? gen : 0;
    }

    private boolean isStale(Request request) {
        synchronized (lock) {
            return request.generation != generation
                    || request.dialogGeneration != dialogGenerationLocked(request.dialogId);
        }
    }

    private void finish(Request request, String result, boolean rateLimit, boolean cancelled) {
        if (request.done != null) {
            request.done.onResult(result, rateLimit, cancelled);
        }
    }

    private void pump() {
        final Request request;
        synchronized (lock) {
            if (pumping || queue.isEmpty()) {
                return;
            }
            request = queue.get(0);
            final long now = System.currentTimeMillis();
            final long waitMs = Math.max(request.notBefore - now, MIN_REQUEST_INTERVAL_MS - (now - lastRequestAt));
            if (waitMs > 0 && lastRequestAt != 0) {
                if (!pumpScheduled) {
                    pumpScheduled = true;
                    AndroidUtilities.runOnUIThread(() -> {
                        synchronized (lock) {
                            pumpScheduled = false;
                        }
                        pump();
                    }, waitMs);
                }
                return;
            }
            queue.remove(0);
            pumping = true;
            lastRequestAt = now;
        }
        if (isStale(request)) {
            synchronized (lock) {
                pumping = false;
            }
            finish(request, null, false, true);
            pump();
            return;
        }
        dispatchTranslate(request.text, request.fromLng, request.toLng, (result, rateLimit) -> {
            synchronized (lock) {
                pumping = false;
            }
            if (result != null) {
                if (request.fromLng != null && request.text.length() <= CACHE_TEXT_LIMIT) {
                    synchronized (lock) {
                        cache.put(cacheKeyFor(request.fromLng, request.toLng, request.text), result);
                    }
                }
                finish(request, result, false, isStale(request));
            } else if (Boolean.TRUE.equals(rateLimit) && request.attempts == 0 && !isStale(request)) {
                request.attempts++;
                request.notBefore = System.currentTimeMillis() + RETRY_DELAY_MS;
                synchronized (lock) {
                    queue.add(0, request);
                }
            } else {
                finish(request, null, Boolean.TRUE.equals(rateLimit), isStale(request));
            }
            pump();
        });
    }

    private void dispatchTranslate(String text, String fromLng, String toLng, Utilities.Callback2<String, Boolean> done) {
        if (PengramConfig.getExternalTranslator() == PengramConfig.EXTERNAL_TRANSLATOR_YANDEX) {
            translateWithYandex(text, fromLng, toLng, done);
        } else {
            org.telegram.ui.Components.TranslateAlert2.alternativeTranslate(text, fromLng, toLng, done);
        }
    }

    // --- Yandex Translate: keyless srv=android endpoint (POST form, JSON reply) ---

    private static final String YANDEX_UUID = UUID.randomUUID().toString().replace("-", "");
    private static final int YANDEX_CHUNK_CHARS = 4500;
    private static final int YANDEX_TIMEOUT_MS = 10000;
    private static final int YANDEX_MAX_RESPONSE_CHARS = 1 << 20;

    /** Нормализация кода языка под Yandex: iw->he, срезаем регион (pt-BR->pt, zh-CN->zh). */
    private static String yandexLang(String lng) {
        if (lng == null) {
            return null;
        }
        String code = lng.trim().toLowerCase(java.util.Locale.ROOT);
        if ("iw".equals(code)) {
            code = "he";
        }
        int cut = code.length();
        final int dash = code.indexOf('-');
        if (dash > 0) {
            cut = Math.min(cut, dash);
        }
        final int underscore = code.indexOf('_');
        if (underscore > 0) {
            cut = Math.min(cut, underscore);
        }
        return code.substring(0, cut);
    }

    private static void translateWithYandex(String text, String fromLng, String toLng, Utilities.Callback2<String, Boolean> done) {
        new Thread(() -> {
            final String to = yandexLang(toLng);
            if (to == null || to.isEmpty()) {
                done.run(null, false);
                return;
            }
            final String from = yandexLang(fromLng);
            final String lang = from == null || from.isEmpty() || from.equals(to) ? to : from + "-" + to;
            try {
                final StringBuilder out = new StringBuilder();
                int start = 0;
                while (start < text.length()) {
                    int end = Math.min(text.length(), start + YANDEX_CHUNK_CHARS);
                    if (end < text.length()) {
                        int cut = end;
                        while (cut > start + 1024 && !Character.isWhitespace(text.charAt(cut - 1))) {
                            cut--;
                        }
                        if (cut > start && Character.isWhitespace(text.charAt(cut - 1))) {
                            end = cut;
                        } else if (Character.isHighSurrogate(text.charAt(end - 1))) {
                            end--;
                        }
                    }
                    final boolean[] rateLimit = new boolean[1];
                    final String piece = yandexTranslateOnce(text.substring(start, end), lang, rateLimit);
                    if (piece == null) {
                        done.run(null, rateLimit[0]);
                        return;
                    }
                    out.append(piece);
                    start = end;
                }
                done.run(out.toString(), false);
            } catch (Throwable e) {
                done.run(null, false);
            }
        }).start();
    }

    private static String yandexTranslateOnce(String text, String lang, boolean[] rateLimit) {
        HttpURLConnection connection = null;
        try {
            final URL url = new URL("https://translate.yandex.net/api/v1/tr.json/translate?&srv=android&id=" + YANDEX_UUID + "-0-0");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(YANDEX_TIMEOUT_MS);
            connection.setReadTimeout(YANDEX_TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", "ru.yandex.translate/21.15.4.21402814 (Xiaomi Redmi K20 Pro; Android 11)");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            connection.setDoOutput(true);
            final String body = "lang=" + Uri.encode(lang) + "&format=plain&text=" + Uri.encode(text);
            try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8))) {
                writer.write(body);
            }
            final int status = connection.getResponseCode();
            final java.io.InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String response = null;
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    final StringBuilder sb = new StringBuilder();
                    final char[] buf = new char[4096];
                    int n;
                    while ((n = reader.read(buf)) != -1) {
                        sb.append(buf, 0, n);
                        if (sb.length() > YANDEX_MAX_RESPONSE_CHARS) {
                            break;
                        }
                    }
                    response = sb.toString();
                }
            }
            return parseYandexResponse(response, status, rateLimit);
        } catch (Throwable e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String parseYandexResponse(String body, int httpStatus, boolean[] rateLimit) {
        if (TextUtils.isEmpty(body)) {
            if (httpStatus == 429) {
                rateLimit[0] = true;
            }
            return null;
        }
        try {
            final JSONObject json = new JSONObject(body);
            final int code = json.optInt("code", httpStatus >= 200 && httpStatus < 300 ? 200 : httpStatus);
            if (code == 429 || code == 1052 || httpStatus == 429) {
                rateLimit[0] = true;
                return null;
            }
            if (code != 200 || !json.has("text")) {
                return null;
            }
            final JSONArray array = json.getJSONArray("text");
            if (array.length() == 0) {
                return null;
            }
            return array.optString(0);
        } catch (Throwable e) {
            return null;
        }
    }

    private static boolean isProtectedEntity(TLRPC.MessageEntity entity) {
        return entity instanceof TLRPC.TL_messageEntityTextUrl
                || entity instanceof TLRPC.TL_messageEntityUrl
                || entity instanceof TLRPC.TL_messageEntityEmail
                || entity instanceof TLRPC.TL_messageEntityPhone
                || entity instanceof TLRPC.TL_messageEntityMention
                || entity instanceof TLRPC.TL_messageEntityMentionName
                || entity instanceof TLRPC.TL_messageEntityBotCommand
                || entity instanceof TLRPC.TL_messageEntityHashtag
                || entity instanceof TLRPC.TL_messageEntityCashtag
                || entity instanceof TLRPC.TL_messageEntityCode
                || entity instanceof TLRPC.TL_messageEntityPre;
    }

    private static Integer mapSegmentPos(ArrayList<int[]> segments, int[] newStarts, int[] newEnds, int pos) {
        for (int i = 0; i < segments.size(); i++) {
            final int[] segment = segments.get(i);
            if (pos == segment[0]) {
                return newStarts[i];
            }
            if (pos == segment[1]) {
                return newEnds[i];
            }
            if (segment[2] == 1 && pos > segment[0] && pos < segment[1]) {
                return newStarts[i] + (pos - segment[0]);
            }
        }
        return null;
    }

    private static TLRPC.MessageEntity cloneEntity(TLRPC.MessageEntity entity) {
        try {
            final TLRPC.MessageEntity copy = (TLRPC.MessageEntity) entity.getClass().getDeclaredConstructor().newInstance();
            Class<?> clazz = entity.getClass();
            while (clazz != null && clazz != Object.class) {
                for (Field field : clazz.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    field.set(copy, field.get(entity));
                }
                clazz = clazz.getSuperclass();
            }
            return copy;
        } catch (Throwable e) {
            return null;
        }
    }

    private void collectRichLeavesInBlocks(ArrayList<TL_iv.PageBlock> blocks, ArrayList<TL_iv.textPlain> out) {
        if (blocks == null) {
            return;
        }
        for (TL_iv.PageBlock block : blocks) {
            collectRichLeavesInBlock(block, out);
        }
    }

    private void collectRichLeavesInBlock(TL_iv.PageBlock block, ArrayList<TL_iv.textPlain> out) {
        if (block == null) {
            return;
        }
        if (block instanceof TL_iv.pageBlockPreformatted) {
            return; // код не переводим
        }
        if (block instanceof TL_iv.pageBlockAuthorDate) {
            return; // имя автора не переводим
        }
        collectRichLeavesInText(block.text, out);
        if (block.caption != null) {
            collectRichLeavesInText(block.caption.text, out);
        }
        if (block instanceof TL_iv.pageBlockBlockquote) {
            collectRichLeavesInText(((TL_iv.pageBlockBlockquote) block).caption, out);
        } else if (block instanceof TL_iv.pageBlockPullquote) {
            collectRichLeavesInText(((TL_iv.pageBlockPullquote) block).caption, out);
        } else if (block instanceof TL_iv.pageBlockBlockquoteBlocks) {
            final TL_iv.pageBlockBlockquoteBlocks blockquoteBlocks = (TL_iv.pageBlockBlockquoteBlocks) block;
            collectRichLeavesInText(blockquoteBlocks.caption, out);
            collectRichLeavesInBlocks(blockquoteBlocks.blocks, out);
        } else if (block instanceof TL_iv.pageBlockGroup) {
            collectRichLeavesInBlocks(((TL_iv.pageBlockGroup) block).blocks, out);
        } else if (block instanceof TL_iv.pageBlockDetails) {
            final TL_iv.pageBlockDetails details = (TL_iv.pageBlockDetails) block;
            collectRichLeavesInText(details.title, out);
            collectRichLeavesInBlocks(details.blocks, out);
        } else if (block instanceof TL_iv.pageBlockList) {
            collectRichLeavesInListItems(((TL_iv.pageBlockList) block).items, out);
        } else if (block instanceof TL_iv.pageBlockOrderedList) {
            collectRichLeavesInOrderedItems(((TL_iv.pageBlockOrderedList) block).items, out);
        } else if (block instanceof TL_iv.pageBlockTable) {
            final TL_iv.pageBlockTable table = (TL_iv.pageBlockTable) block;
            collectRichLeavesInText(table.title, out);
            if (table.rows != null) {
                for (TL_iv.pageTableRow row : table.rows) {
                    if (row == null || row.cells == null) {
                        continue;
                    }
                    for (TL_iv.pageTableCell cell : row.cells) {
                        if (cell != null) {
                            collectRichLeavesInText(cell.text, out);
                        }
                    }
                }
            }
        }
    }

    private void collectRichLeavesInListItems(ArrayList<TL_iv.PageListItem> items, ArrayList<TL_iv.textPlain> out) {
        if (items == null) {
            return;
        }
        for (TL_iv.PageListItem item : items) {
            if (item instanceof TL_iv.TL_pageListItemText) {
                collectRichLeavesInText(((TL_iv.TL_pageListItemText) item).text, out);
            } else if (item instanceof TL_iv.TL_pageListItemBlocks) {
                collectRichLeavesInBlocks(((TL_iv.TL_pageListItemBlocks) item).blocks, out);
            }
        }
    }

    private void collectRichLeavesInOrderedItems(ArrayList<TL_iv.PageListOrderedItem> items, ArrayList<TL_iv.textPlain> out) {
        if (items == null) {
            return;
        }
        for (TL_iv.PageListOrderedItem item : items) {
            if (item instanceof TL_iv.TL_pageListOrderedItemText) {
                collectRichLeavesInText(((TL_iv.TL_pageListOrderedItemText) item).text, out);
            } else if (item instanceof TL_iv.TL_pageListOrderedItemBlocks) {
                collectRichLeavesInBlocks(((TL_iv.TL_pageListOrderedItemBlocks) item).blocks, out);
            }
        }
    }

    private void collectRichLeavesInText(TL_iv.RichText richText, ArrayList<TL_iv.textPlain> out) {
        if (richText == null) {
            return;
        }
        if (richText instanceof TL_iv.textPlain) {
            out.add((TL_iv.textPlain) richText);
            return;
        }
        if (richText instanceof TL_iv.textConcat) {
            if (richText.texts != null) {
                for (TL_iv.RichText child : richText.texts) {
                    collectRichLeavesInText(child, out);
                }
            }
            return;
        }
        if (richText instanceof TL_iv.textBold
                || richText instanceof TL_iv.textItalic
                || richText instanceof TL_iv.textUnderline
                || richText instanceof TL_iv.textStrike
                || richText instanceof TL_iv.textSpoiler
                || richText instanceof TL_iv.textMarked
                || richText instanceof TL_iv.textSubscript
                || richText instanceof TL_iv.textSuperscript
                || richText instanceof TL_iv.textUrl) {
            collectRichLeavesInText(richText.text, out);
        }
        // остальные типы (mention, email, phone, hashtag, code, image, math...) не переводим
    }
}
