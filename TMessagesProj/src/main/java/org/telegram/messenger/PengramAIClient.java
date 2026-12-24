package org.telegram.messenger;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;

/**
 * Pengram: разговор с выбранным сервисом по OpenAI-совместимому протоколу.
 *
 * Запрос уходит прямо с устройства на указанный адрес: ни ключ, ни текст не
 * проходят через чужие серверы Pengram — их попросту нет. Поддержана как
 * обычная отправка, так и потоковая (ответ приходит кусками по мере набора).
 */
public final class PengramAIClient {

    public interface Listener {
        /** очередной кусок текста при потоковой передаче */
        void onChunk(String text);

        /** ответ целиком */
        void onDone(String text);

        /** поток оборвался, но кусок ответа уже есть: текст важнее причины */
        default void onPartial(String text, String error) {
            onDone(text);
        }

        void onError(String message);
    }

    /** ручка отмены запроса: закрытие листа ИИ обрывает сетевой обмен */
    public interface Cancellable {
        void cancel();
    }

    private static final class CallState {
        final java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean(false);
        volatile HttpURLConnection connection;
    }

    /** одна реплика разговора */
    public static class Turn {
        public final String role;
        public final String content;
        /** data: URL картинок (уменьшенных вызывающим кодом) или null */
        public final List<String> images;

        public Turn(String role, String content) {
            this.role = role;
            this.content = content;
            this.images = null;
        }

        public Turn(String role, String content, List<String> images) {
            this.role = role;
            this.content = content;
            this.images = images;
        }
    }

    private PengramAIClient() {
    }

    private static final int MAX_REQUEST_BYTES = 8 * 1024 * 1024;
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;
    /** поток сырых SSE-байт: служебный JSON на кусок съедает бюджет кратно тексту */
    private static final int MAX_STREAM_BYTES = 8 * 1024 * 1024;
    private static final int MAX_STREAM_CHARS = 128 * 1024;
    private static final int MAX_STREAM_EVENTS = 65536;
    /** история режется здесь, а не у вызывающих: ни один путь не унесёт лишнего */
    private static final int MAX_HISTORY_TURNS = 12;
    private static final int MAX_TURN_CHARS = 8000;
    private static final int MAX_TURN_IMAGES = 4;
    /** повторов при 429/5xx/таймауте: всего попыток — первая плюс столько */
    private static final int MAX_RETRIES = 2;

    /**
     * Ограничить историю для любого вызывающего: последние MAX_HISTORY_TURNS
     * реплик, каждая не длиннее MAX_TURN_CHARS, картинки — первые по счёту.
     * Исходный список не трогаем (снапшот на время запроса).
     */
    static List<Turn> boundedTurns(List<Turn> turns) {
        final ArrayList<Turn> result = new ArrayList<>();
        if (turns == null || turns.isEmpty()) {
            return result;
        }
        final int from = Math.max(0, turns.size() - MAX_HISTORY_TURNS);
        for (int i = from; i < turns.size(); i++) {
            final Turn turn = turns.get(i);
            if (turn == null) {
                continue;
            }
            String content = turn.content == null ? "" : turn.content;
            if (content.length() > MAX_TURN_CHARS) {
                content = content.substring(0, MAX_TURN_CHARS);
            }
            List<String> images = turn.images;
            if (images != null && images.size() > MAX_TURN_IMAGES) {
                images = new ArrayList<>(images.subList(0, MAX_TURN_IMAGES));
            }
            result.add(new Turn(turn.role, content, images));
        }
        return result;
    }

    /** Пауза перед повтором: Retry-After провайдера (секунды, потолок 10 с), иначе экспонента. */
    private static long retryDelayMs(HttpURLConnection connection, int attempt) {
        try {
            final String header = connection != null ? connection.getHeaderField("Retry-After") : null;
            if (header != null) {
                final long seconds = Long.parseLong(header.trim());
                if (seconds > 0) {
                    return Math.min(10_000L, seconds * 1000L);
                }
            }
        } catch (Throwable ignore) {
        }
        return Math.min(8000L, 800L << attempt);
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
    private static volatile DispatchQueue queue;
    // Auto replies must not sit behind a stalled manual request. Bound both workers and backlog.
    private static final ThreadPoolExecutor autoQueue = new ThreadPoolExecutor(2, 2, 0,
            TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16), runnable -> {
                Thread thread = new Thread(runnable, "pengramAutoAI");
                thread.setDaemon(true);
                return thread;
            });

    private static DispatchQueue queue() {
        if (queue == null) {
            synchronized (PengramAIClient.class) {
                if (queue == null) {
                    queue = new DispatchQueue("pengramAI");
                }
            }
        }
        return queue;
    }

    /** короткая проверка связи: попросить модель ответить одним словом */
    public static void check(PengramAI.Service service, Listener listener) {
        final ArrayList<Turn> turns = new ArrayList<>();
        turns.add(new Turn("user", "ping"));
        ask(service, null, turns, false, listener);
    }

    public static Cancellable ask(PengramAI.Service service, String systemPrompt, List<Turn> turns,
                           boolean stream, Listener listener) {
        final CallState state = new CallState();
        final Cancellable handle = () -> {
            state.cancelled.set(true);
            final HttpURLConnection connection = state.connection;
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignore) {
                }
            }
        };
        if (service == null || !service.isReady()) {
            post(() -> listener.onError(LocaleController.getString(R.string.PengramAINoService)));
            return handle;
        }
        queue().postRunnable(() -> run(service, systemPrompt, turns, stream, listener, state, false, 0));
        return handle;
    }

    public static void askAuto(PengramAI.Service service, String systemPrompt, List<Turn> turns,
                               Listener listener) {
        if (service == null || !service.isReady()) {
            post(() -> listener.onError(LocaleController.getString(R.string.PengramAINoService)));
            return;
        }
        try {
            autoQueue.execute(() -> run(service, systemPrompt, turns, false, listener, new CallState(), false, 0));
        } catch (RejectedExecutionException e) {
            post(() -> listener.onError(LocaleController.getString(R.string.PengramAIErrorNetwork)));
        }
    }

    private static void post(Runnable runnable) {
        AndroidUtilities.runOnUIThread(runnable);
    }

    private static void run(PengramAI.Service service, String systemPrompt, List<Turn> turns,
                            boolean stream, Listener listener, CallState state, boolean retriedPlain, int attempt) {
        if (state.cancelled.get()) {
            return;
        }
        HttpURLConnection connection = null;
        try {
            final JSONObject body = new JSONObject();
            body.put("model", service.model);
            body.put("stream", stream);
            final JSONArray messages = new JSONArray();
            if (!TextUtils.isEmpty(systemPrompt)) {
                final JSONObject sys = new JSONObject();
                sys.put("role", "system");
                sys.put("content", systemPrompt);
                messages.put(sys);
            }
            for (Turn turn : boundedTurns(turns)) {
                final JSONObject m = new JSONObject();
                m.put("role", turn.role);
                if (turn.images != null && !turn.images.isEmpty()) {
                    // OpenAI-совместимые части контента: текст + картинки data:URL
                    final JSONArray parts = new JSONArray();
                    final JSONObject textPart = new JSONObject();
                    textPart.put("type", "text");
                    textPart.put("text", turn.content == null ? "" : turn.content);
                    parts.put(textPart);
                    for (String image : turn.images) {
                        if (TextUtils.isEmpty(image)) {
                            continue;
                        }
                        final JSONObject imagePart = new JSONObject();
                        imagePart.put("type", "image_url");
                        final JSONObject imageUrl = new JSONObject();
                        imageUrl.put("url", image);
                        imagePart.put("image_url", imageUrl);
                        parts.put(imagePart);
                    }
                    m.put("content", parts);
                } else {
                    m.put("content", turn.content);
                }
                messages.put(m);
            }
            body.put("messages", messages);

            final String endpoint = service.endpoint();
            if (!PengramAITransport.isSafeEndpoint(endpoint)) throw new IOException("Unsafe AI endpoint");
            final byte[] request = body.toString().getBytes(StandardCharsets.UTF_8);
            if (request.length > MAX_REQUEST_BYTES) throw new IOException("AI request too large");
            // Never follow a redirect carrying Authorization or prompt text.
            // localhost always connects to a literal loopback address (no DNS rebinding).
            URL target = new URL(endpoint);
            if ("http".equalsIgnoreCase(target.getProtocol())
                    && "localhost".equalsIgnoreCase(target.getHost())) {
                target = new URL("http", "127.0.0.1", target.getPort(), target.getFile());
            }
            connection = (HttpURLConnection) target.openConnection();
            state.connection = connection;
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(stream ? 180000 : 90000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", stream ? "text/event-stream" : "application/json");
            if (!TextUtils.isEmpty(service.apiKey)) {
                connection.setRequestProperty("Authorization", "Bearer " + service.apiKey.trim());
            }
            try (OutputStream os = connection.getOutputStream()) {
                os.write(request);
            }
            if (state.cancelled.get()) {
                return;
            }

            final int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                final String error = read(connection.getErrorStream());
                if (stream && code == 400 && !retriedPlain && !state.cancelled.get()) {
                    // провайдер не принял поток/параметры — повторяем обычным запросом
                    run(service, systemPrompt, turns, false, listener, state, true, attempt);
                    return;
                }
                final boolean retryable = code == 429 || (code >= 500 && code < 600);
                if (retryable && attempt < MAX_RETRIES && !state.cancelled.get()) {
                    final long delay = retryDelayMs(connection, attempt);
                    state.connection = null;
                    connection.disconnect();
                    sleepQuietly(delay);
                    if (!state.cancelled.get()) {
                        run(service, systemPrompt, turns, stream, listener, state, retriedPlain, attempt + 1);
                        return;
                    }
                }
                postCancelled(state, () -> listener.onError(describe(code, error)));
                return;
            }

            if (stream) {
                readStream(connection.getInputStream(), listener, state);
            } else {
                final String answer = extract(read(connection.getInputStream()));
                postCancelled(state, () -> listener.onDone(answer));
            }
        } catch (Throwable e) {
            final boolean transientNetwork = !stream && attempt < MAX_RETRIES && !state.cancelled.get()
                    && (e instanceof java.net.SocketTimeoutException
                    || e instanceof java.net.ConnectException
                    || e instanceof java.io.InterruptedIOException);
            if (transientNetwork) {
                sleepQuietly(Math.min(8000L, 800L << attempt));
                if (!state.cancelled.get()) {
                    run(service, systemPrompt, turns, stream, listener, state, retriedPlain, attempt + 1);
                    return;
                }
            }
            if (!state.cancelled.get()) {
                FileLog.e(e);
                final String message = e.getMessage();
                postCancelled(state, () -> listener.onError(TextUtils.isEmpty(message)
                        ? LocaleController.getString(R.string.PengramAIErrorNetwork) : message));
            }
        } finally {
            state.connection = null;
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    /** колбэки отменённого запроса наружу не ходят — слушатель уже закрыт */
    private static void postCancelled(CallState state, Runnable runnable) {
        if (!state.cancelled.get()) {
            post(runnable);
        }
    }

    /** понятная человеку причина отказа вместо голого кода */
    private static String describe(int code, String error) {
        String detail = null;
        try {
            if (!TextUtils.isEmpty(error)) {
                final JSONObject o = new JSONObject(error);
                final JSONObject err = o.optJSONObject("error");
                detail = err != null && !err.isNull("message") ? err.optString("message")
                        : o.isNull("message") ? null : o.optString("message");
            }
        } catch (Throwable ignore) {
        }
        if (TextUtils.isEmpty(detail)) {
            if (code == 401 || code == 403) {
                return LocaleController.getString(R.string.PengramAIErrorKey);
            }
            if (code == 404) {
                return LocaleController.getString(R.string.PengramAIErrorModel);
            }
            if (code == 429) {
                return LocaleController.getString(R.string.PengramAIErrorLimit);
            }
            return "HTTP " + code;
        }
        return detail;
    }

    private static String read(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        final StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                bounded(stream, MAX_RESPONSE_BYTES), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static InputStream bounded(InputStream source, int maxBytes) {
        return new FilterInputStream(source) {
            int remaining = maxBytes;
            @Override public int read() throws IOException {
                if (remaining == 0) {
                    if (super.read() == -1) return -1;
                    throw new IOException("AI response too large");
                }
                int value = super.read();
                if (value != -1) remaining--;
                return value;
            }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                if (remaining == 0) {
                    if (super.read() == -1) return -1;
                    throw new IOException("AI response too large");
                }
                int count = super.read(bytes, offset, Math.min(length, remaining));
                if (count > 0) remaining -= count;
                return count;
            }
        };
    }

    /** разбор потока server-sent events: строки «data: {…}» до «data: [DONE]» */
    private static void readStream(InputStream stream, Listener listener, CallState state) {
        final StringBuilder answer = new StringBuilder();
        int events = 0;
        boolean overflow = false;
        String streamError = null;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                bounded(stream, MAX_STREAM_BYTES), StandardCharsets.UTF_8))) {
            String line;
            outer:
            while ((line = reader.readLine()) != null) {
                if (state.cancelled.get()) {
                    return;
                }
                if (!line.startsWith("data:")) {
                    continue;
                }
                if (++events > MAX_STREAM_EVENTS) {
                    overflow = true;
                    break outer;
                }
                final String payload = line.substring(5).trim();
                if (TextUtils.isEmpty(payload) || "[DONE]".equals(payload)) {
                    continue;
                }
                try {
                    final JSONObject chunk = new JSONObject(payload);
                    final JSONArray choices = chunk.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) {
                        continue;
                    }
                    final JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
                    final String piece = delta == null ? "" : contentText(delta.opt("content"));
                    if (!TextUtils.isEmpty(piece)) {
                        // переполнение не бросаем исключением внутрь catch ниже —
                        // раньше проверка длины молча глоталась, и работал только байтовый потолок
                        if (answer.length() + piece.length() > MAX_STREAM_CHARS) {
                            overflow = true;
                            break outer;
                        }
                        answer.append(piece);
                        postCancelled(state, () -> listener.onChunk(piece));
                    }
                } catch (Throwable ignore) {
                }
            }
        } catch (Throwable e) {
            if (state.cancelled.get()) {
                return;
            }
            streamError = e.getMessage();
            FileLog.e(e);
        }
        if (state.cancelled.get()) {
            return;
        }
        final String text = answer.toString().trim();
        if (!TextUtils.isEmpty(text) && (overflow || streamError != null)) {
            // обрыв посреди ответа: показываем что успели, причину — отдельно
            final String errorText = overflow
                    ? LocaleController.getString(R.string.PengramAIErrorTooLong)
                    : TextUtils.isEmpty(streamError) ? LocaleController.getString(R.string.PengramAIErrorNetwork) : streamError;
            final String partial = text;
            postCancelled(state, () -> listener.onPartial(partial, errorText));
            return;
        }
        final boolean wasOverflow = overflow;
        postCancelled(state, () -> {
            if (TextUtils.isEmpty(text)) {
                listener.onError(wasOverflow
                        ? LocaleController.getString(R.string.PengramAIErrorTooLong)
                        : LocaleController.getString(R.string.PengramAIErrorEmpty));
            } else {
                listener.onDone(text);
            }
        });
    }

    /**
     * Текст content-поля: строка как есть, массив частей — только текстовые.
     * JSONObject.NULL обязан давать пустоту, иначе optString превращает его
     * в слово «null» посреди ответа.
     */
    private static String contentText(Object content) {
        if (content == null || content == JSONObject.NULL) {
            return "";
        }
        if (content instanceof String) {
            return (String) content;
        }
        if (content instanceof JSONArray) {
            final JSONArray arr = (JSONArray) content;
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                final JSONObject part = arr.optJSONObject(i);
                if (part == null) {
                    continue;
                }
                final String type = part.isNull("type") ? "" : part.optString("type", "");
                if ("text".equals(type) && !part.isNull("text")) {
                    sb.append(part.optString("text", ""));
                }
            }
            return sb.toString();
        }
        return "";
    }

    private static String extract(String json) {
        try {
            final JSONObject o = new JSONObject(json);
            final JSONArray choices = o.optJSONArray("choices");
            if (choices != null && choices.length() > 0) {
                final JSONObject message = choices.getJSONObject(0).optJSONObject("message");
                if (message != null) {
                    final String content = contentText(message.opt("content"));
                    if (!TextUtils.isEmpty(content)) {
                        return content.trim();
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return "";
    }
}
