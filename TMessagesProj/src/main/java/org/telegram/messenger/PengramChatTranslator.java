package org.telegram.messenger;
import org.telegram.tlgen.*;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;

/**
 * Pengram: очередь внешних переводов чата без Premium.
 *
 * Провайдеры: Google (client=gtx, через существующий
 * {@link org.telegram.ui.Components.TranslateAlert2#alternativeTranslate}),
 * Yandex (srv=android, без ключа) и Microsoft (опубликованная схема подписи
 * приложения MSTranslatorAndroidApp); режим Auto идёт по цепочке
 * Microsoft → Yandex → Google до первого успеха. Поверх любого — последовательная
 * очередь с минимальным интервалом между запросами, кэш с учётом провайдера и
 * языков, до трёх попыток с экспоненциальной паузой при 429/5xx/сетевых
 * сбоях, защита URL/упоминаний/кода плейсхолдерами и отмена по поколению
 * (глобальная и по диалогу; активный HTTP-запрос при этом обрывается).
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
    /** всего попыток на запрос (первая + повторы) при 429/5xx/сетевом сбое */
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_BASE_MS = 700;
    private static final long RETRY_CAP_MS = 8000;

    // исходы провайдеров: повторы и цепочка Auto принимают решения по ним
    private static final int KIND_OK = 0;
    private static final int KIND_RATE_LIMIT = 1;
    private static final int KIND_TRANSIENT = 2;
    private static final int KIND_FATAL = 3;

    private interface ProviderCallback {
        void onResult(String result, int kind);
    }

    /** активный HTTP-запрос провайдера (очередь последовательная — он один) */
    private static volatile HttpURLConnection activeConnection;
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

    /**
     * Должен ли перевод идти внешним провайдером, а не сервером Telegram.
     * Premium-аккаунт переводит сервером Telegram, как в стоке. Внешний путь —
     * для бесплатных аккаунтов (режим Auto теперь по умолчанию: иначе перевод
     * чатов без Premium недоступен вовсе) и всегда, когда пользователь явно
     * выбрал конкретный внешний провайдер в настройках Pengram.
     */
    public static boolean shouldUseExternalForDialog(int account, long dialogId) {
        if (!isEnabledForDialog(dialogId)) {
            return false;
        }
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT
                || !UserConfig.getInstance(account).isPremium()) {
            return true;
        }
        final int provider = PengramConfig.getExternalTranslator();
        return provider == PengramConfig.EXTERNAL_TRANSLATOR_GOOGLE
            || provider == PengramConfig.EXTERNAL_TRANSLATOR_YANDEX
            || provider == PengramConfig.EXTERNAL_TRANSLATOR_MICROSOFT;
    }

    /**
     * Pengram: подпись реально используемого внешнего переводчика для плашки
     * перевода — честнее стокового «Powered by Cocoon», когда переводит
     * неофициальный движок.
     */
    public static String getExternalProviderLabel() {
        switch (PengramConfig.getExternalTranslator()) {
            case PengramConfig.EXTERNAL_TRANSLATOR_GOOGLE:
                return LocaleController.getString(R.string.PengramExternalTranslatorGoogle);
            case PengramConfig.EXTERNAL_TRANSLATOR_YANDEX:
                return LocaleController.getString(R.string.PengramExternalTranslatorYandex);
            case PengramConfig.EXTERNAL_TRANSLATOR_MICROSOFT:
                return LocaleController.getString(R.string.PengramExternalTranslatorMicrosoft);
            case PengramConfig.EXTERNAL_TRANSLATOR_AUTO:
                return LocaleController.getString(R.string.PengramExternalTranslatorAuto);
            default:
                return LocaleController.getString(R.string.PengramExternalTranslatorTelegram);
        }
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
        // Pengram: у Premium-аккаунта источник всегда определяет провайдер (auto) —
        // явный язык из одиночного перевода может врать, а плашке нужен настоящий ориг.
        if (fromLng != null && accountNum >= 0 && accountNum < UserConfig.MAX_ACCOUNT_COUNT
                && UserConfig.getInstance(accountNum).isPremium()) {
            fromLng = null;
        }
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
    public void translateRichMessage(TLGen_RichMessage rich, String fromLng, String toLng, long dialogId, TranslationCallback<TLGen_RichMessage> done) {
        if (rich == null) {
            if (done != null) {
                done.onResult(null, false, false);
            }
            return;
        }
        final TLGen_RichMessage copy;
        try {
            final NativeByteBuffer buffer = new NativeByteBuffer(rich.getObjectSize());
            rich.serializeToStream(buffer);
            buffer.reuse();
            copy = TLGen_RichMessage.TLdeserialize(buffer, buffer.readInt32(false), false);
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
        final HttpURLConnection connection = activeConnection;
        if (connection != null) {
            try {
                connection.disconnect();
            } catch (Throwable ignore) {
            }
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
        final PengramTranslatorTokens.Protected protectedText = PengramTranslatorTokens.protect(request.text);
        final boolean[] retriedPlain = new boolean[]{protectedText.tokens.isEmpty()};
        dispatchTranslate(protectedText.text, request.fromLng, request.toLng, (result, kind) -> {
            String restored = result;
            if (result != null && !protectedText.tokens.isEmpty()) {
                restored = PengramTranslatorTokens.restore(result, protectedText.tokens);
                if (restored == null && !retriedPlain[0]) {
                    // сервис потерял плейсхолдер — повторяем тем же провайдером без защиты
                    retriedPlain[0] = true;
                    dispatchTranslate(request.text, request.fromLng, request.toLng,
                            (plainResult, plainKind) -> onDispatchDone(request, plainResult, plainKind));
                    return;
                }
            }
            onDispatchDone(request, restored, kind);
        });
    }

    private void onDispatchDone(Request request, String result, int kind) {
        synchronized (lock) {
            pumping = false;
        }
        if (result != null) {
            if (request.fromLng != null && request.text.length() <= CACHE_TEXT_LIMIT) {
                String key;
                synchronized (lock) {
                    key = cacheKeyFor(request.fromLng, request.toLng, request.text);
                    cache.put(key, result);
                }
            }
            finish(request, result, false, isStale(request));
        } else if ((kind == KIND_RATE_LIMIT || kind == KIND_TRANSIENT)
                && request.attempts < MAX_ATTEMPTS - 1 && !isStale(request)) {
            request.attempts++;
            long backoff = Math.min(RETRY_CAP_MS, RETRY_BASE_MS << (request.attempts - 1));
            if (kind == KIND_RATE_LIMIT) {
                backoff = Math.max(backoff, 1500);
            }
            request.notBefore = System.currentTimeMillis() + backoff;
            synchronized (lock) {
                queue.add(0, request);
            }
        } else {
            finish(request, null, kind == KIND_RATE_LIMIT, isStale(request));
        }
        pump();
    }

    private void dispatchTranslate(String text, String fromLng, String toLng, ProviderCallback done) {
        final int mode = PengramConfig.getExternalTranslator();
        if (mode == PengramConfig.EXTERNAL_TRANSLATOR_AUTO) {
            translateChain(text, fromLng, toLng,
                    new int[]{PengramConfig.EXTERNAL_TRANSLATOR_MICROSOFT,
                            PengramConfig.EXTERNAL_TRANSLATOR_YANDEX,
                            PengramConfig.EXTERNAL_TRANSLATOR_GOOGLE},
                    0, false, done);
        } else {
            dispatchSingle(mode, text, fromLng, toLng, done);
        }
    }

    private static void dispatchSingle(int mode, String text, String fromLng, String toLng, ProviderCallback done) {
        if (mode == PengramConfig.EXTERNAL_TRANSLATOR_YANDEX) {
            translateWithYandex(text, fromLng, toLng, done);
        } else if (mode == PengramConfig.EXTERNAL_TRANSLATOR_MICROSOFT) {
            translateWithMicrosoft(text, fromLng, toLng, done);
        } else {
            org.telegram.ui.Components.TranslateAlert2.alternativeTranslate(text, fromLng, toLng,
                    (result, rateLimit) -> done.onResult(result,
                            result != null ? KIND_OK
                                    : Boolean.TRUE.equals(rateLimit) ? KIND_RATE_LIMIT : KIND_TRANSIENT));
        }
    }

    /** Auto: провайдеры по очереди до первого успеха; итоговая ошибка — RATE, если хоть один упёрся в лимит. */
    private static void translateChain(String text, String fromLng, String toLng, int[] order, int index,
                                       boolean sawRateLimit, ProviderCallback done) {
        if (index >= order.length) {
            done.onResult(null, sawRateLimit ? KIND_RATE_LIMIT : KIND_TRANSIENT);
            return;
        }
        dispatchSingle(order[index], text, fromLng, toLng, (result, kind) -> {
            if (result != null) {
                done.onResult(result, KIND_OK);
            } else {
                translateChain(text, fromLng, toLng, order, index + 1,
                        sawRateLimit || kind == KIND_RATE_LIMIT, done);
            }
        });
    }

    /** Граница следующего куска: по последнему пробелу до лимита, не разрезая суррогатную пару. */
    private static int chunkEnd(String text, int start, int limit) {
        int end = Math.min(text.length(), start + limit);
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
        return end;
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

    private static void translateWithYandex(String text, String fromLng, String toLng, ProviderCallback done) {
        new Thread(() -> {
            final String to = yandexLang(toLng);
            if (to == null || to.isEmpty()) {
                done.onResult(null, KIND_FATAL);
                return;
            }
            final String from = yandexLang(fromLng);
            final String lang = from == null || from.isEmpty() || from.equals(to) ? to : from + "-" + to;
            try {
                final StringBuilder out = new StringBuilder();
                int start = 0;
                while (start < text.length()) {
                    final int end = chunkEnd(text, start, YANDEX_CHUNK_CHARS);
                    final int[] kind = new int[]{KIND_TRANSIENT};
                    final String piece = yandexTranslateOnce(text.substring(start, end), lang, kind);
                    if (piece == null) {
                        done.onResult(null, kind[0]);
                        return;
                    }
                    out.append(piece);
                    start = end;
                }
                done.onResult(out.toString(), KIND_OK);
            } catch (Throwable e) {
                done.onResult(null, KIND_TRANSIENT);
            }
        }).start();
    }

    private static String yandexTranslateOnce(String text, String lang, int[] kind) {
        kind[0] = KIND_TRANSIENT;
        HttpURLConnection connection = null;
        try {
            final URL url = new URL("https://translate.yandex.net/api/v1/tr.json/translate?&srv=android&id=" + YANDEX_UUID + "-0-0");
            connection = (HttpURLConnection) url.openConnection();
            activeConnection = connection;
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
            return parseYandexResponse(response, status, kind);
        } catch (Throwable e) {
            return null;
        } finally {
            if (activeConnection == connection) {
                activeConnection = null;
            }
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String parseYandexResponse(String body, int httpStatus, int[] kind) {
        if (TextUtils.isEmpty(body)) {
            kind[0] = httpStatus == 429 ? KIND_RATE_LIMIT : KIND_TRANSIENT;
            return null;
        }
        try {
            final JSONObject json = new JSONObject(body);
            final int code = json.optInt("code", httpStatus >= 200 && httpStatus < 300 ? 200 : httpStatus);
            if (code == 429 || code == 1052 || httpStatus == 429) {
                kind[0] = KIND_RATE_LIMIT;
                return null;
            }
            if (code != 200 || !json.has("text")) {
                kind[0] = code >= 500 || httpStatus >= 500 ? KIND_TRANSIENT : KIND_FATAL;
                return null;
            }
            final JSONArray array = json.getJSONArray("text");
            if (array.length() == 0) {
                kind[0] = KIND_TRANSIENT;
                return null;
            }
            return array.optString(0);
        } catch (Throwable e) {
            kind[0] = KIND_TRANSIENT;
            return null;
        }
    }

    // --- Microsoft Translator: опубликованная схема подписи MSTranslatorAndroidApp ---

    // Ключ подписи официального Android-приложения Microsoft Translator —
    // публичный параметр опубликованных клиентов (HMAC-ключ, не секрет учётки).
    private static final String MICROSOFT_SIGNING_KEY = "oik6PdDdMnOXemTbwvMn9de/h9lFnfBaCWbGMMZqqoSaQaqUOqjVGm5NqsmjcBI1x+sS9ugjB55HEJWRiFXYFw";
    private static final int MICROSOFT_CHUNK_CHARS = 4500;
    private static final int MICROSOFT_TIMEOUT_MS = 10000;
    private static final int MICROSOFT_MAX_RESPONSE_CHARS = 1 << 20;

    private static void translateWithMicrosoft(String text, String fromLng, String toLng, ProviderCallback done) {
        new Thread(() -> {
            final String to = toLng == null ? "" : toLng.trim();
            if (to.isEmpty()) {
                done.onResult(null, KIND_FATAL);
                return;
            }
            String from = fromLng == null ? "" : fromLng.trim();
            if (from.equalsIgnoreCase("auto")) {
                from = "";
            }
            try {
                final StringBuilder out = new StringBuilder();
                int start = 0;
                while (start < text.length()) {
                    final int end = chunkEnd(text, start, MICROSOFT_CHUNK_CHARS);
                    final int[] kind = new int[]{KIND_TRANSIENT};
                    final String piece = microsoftTranslateOnce(text.substring(start, end), from, to, kind);
                    if (piece == null) {
                        done.onResult(null, kind[0]);
                        return;
                    }
                    out.append(piece);
                    start = end;
                }
                done.onResult(out.toString(), KIND_OK);
            } catch (Throwable e) {
                done.onResult(null, KIND_TRANSIENT);
            }
        }).start();
    }

    private static String microsoftTranslateOnce(String text, String from, String to, int[] kind) {
        kind[0] = KIND_TRANSIENT;
        final String signature;
        try {
            signature = microsoftSignature(microsoftPath(from, to));
        } catch (Throwable e) {
            kind[0] = KIND_FATAL;
            return null;
        }
        HttpURLConnection connection = null;
        try {
            final URL url = new URL("https://" + microsoftPath(from, to));
            connection = (HttpURLConnection) url.openConnection();
            activeConnection = connection;
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(MICROSOFT_TIMEOUT_MS);
            connection.setReadTimeout(MICROSOFT_TIMEOUT_MS);
            connection.setRequestProperty("X-Mt-Signature", signature);
            connection.setRequestProperty("User-Agent", "okhttp/4.5.0");
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setDoOutput(true);
            final JSONArray bodyArray = new JSONArray();
            bodyArray.put(new JSONObject().put("Text", text));
            final byte[] requestBytes = bodyArray.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = connection.getOutputStream()) {
                os.write(requestBytes);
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
                        if (sb.length() > MICROSOFT_MAX_RESPONSE_CHARS) {
                            break;
                        }
                    }
                    response = sb.toString();
                }
            }
            return parseMicrosoftResponse(response, status, kind);
        } catch (Throwable e) {
            return null;
        } finally {
            if (activeConnection == connection) {
                activeConnection = null;
            }
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String microsoftPath(String from, String to) {
        return "api.cognitive.microsofttranslator.com/translate?api-version=3.0&from=" + from
                + "&to=" + to + "&textType=plain";
    }

    /** Подпись X-Mt-Signature: HMAC-SHA256 по нижнему регистру (схема + закодированный путь + дата + nonce). */
    private static String microsoftSignature(String path) throws Exception {
        final String nonce = UUID.randomUUID().toString().replace("-", "");
        final java.text.SimpleDateFormat format =
                new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss", java.util.Locale.US);
        format.setTimeZone(java.util.TimeZone.getTimeZone("GMT"));
        final String date = format.format(new java.util.Date()).toLowerCase(java.util.Locale.US) + "GMT";
        final String payload = ("MSTranslatorAndroidApp" + URLEncoder.encode(path, "UTF-8") + date + nonce)
                .toLowerCase(java.util.Locale.US);
        final javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(Base64.decode(MICROSOFT_SIGNING_KEY, Base64.NO_WRAP), "HmacSHA256"));
        final String hmac = Base64.encodeToString(
                mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        return "MSTranslatorAndroidApp::" + hmac + "::" + date + "::" + nonce;
    }

    private static String parseMicrosoftResponse(String body, int httpStatus, int[] kind) {
        if (TextUtils.isEmpty(body)) {
            kind[0] = httpStatus == 429 ? KIND_RATE_LIMIT : KIND_TRANSIENT;
            return null;
        }
        try {
            if (!body.startsWith("[")) {
                int code = 0;
                try {
                    final JSONObject error = new JSONObject(body).optJSONObject("error");
                    if (error != null) {
                        code = error.optInt("code");
                    }
                } catch (Throwable ignore) {
                }
                if (httpStatus == 429 || code == 429001) {
                    kind[0] = KIND_RATE_LIMIT;
                } else if (httpStatus == 401 || code / 1000 == 401) {
                    kind[0] = KIND_FATAL;
                } else if (httpStatus >= 500 && httpStatus < 600) {
                    kind[0] = KIND_TRANSIENT;
                } else {
                    kind[0] = KIND_FATAL;
                }
                return null;
            }
            final JSONArray array = new JSONArray(body);
            if (array.length() == 0) {
                kind[0] = KIND_TRANSIENT;
                return null;
            }
            final String translated = array.getJSONObject(0).getJSONArray("translations")
                    .getJSONObject(0).optString("text", null);
            if (TextUtils.isEmpty(translated)) {
                kind[0] = KIND_TRANSIENT;
                return null;
            }
            return translated;
        } catch (Throwable e) {
            kind[0] = KIND_TRANSIENT;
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
                for (TLGen_PageTableRow row : table.rows) {
                    if (row == null || row.cells == null) {
                        continue;
                    }
                    for (TLGen_PageTableCell cell : row.cells) {
                        if (cell != null) {
                            collectRichLeavesInText(cell.text, out);
                        }
                    }
                }
            }
        }
    }

    private void collectRichLeavesInListItems(ArrayList<TLGen_PageListItem> items, ArrayList<TL_iv.textPlain> out) {
        if (items == null) {
            return;
        }
        for (TLGen_PageListItem item : items) {
            if (item instanceof TLGen_PageListItem_pageListItemText) {
                collectRichLeavesInText(((TLGen_PageListItem_pageListItemText) item).text, out);
            } else if (item instanceof TLGen_PageListItem_pageListItemBlocks) {
                collectRichLeavesInBlocks(((TLGen_PageListItem_pageListItemBlocks) item).blocks, out);
            }
        }
    }

    private void collectRichLeavesInOrderedItems(ArrayList<TLGen_PageListOrderedItem> items, ArrayList<TL_iv.textPlain> out) {
        if (items == null) {
            return;
        }
        for (TLGen_PageListOrderedItem item : items) {
            if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemText) {
                collectRichLeavesInText(((TLGen_PageListOrderedItem_pageListOrderedItemText) item).text, out);
            } else if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemBlocks) {
                collectRichLeavesInBlocks(((TLGen_PageListOrderedItem_pageListOrderedItemBlocks) item).blocks, out);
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
