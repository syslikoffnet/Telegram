package org.telegram.messenger;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Серверные бейджи профиля Pengram (логика уровня exteraGram profiles API,
 * визуал и код — собственные, без чужих ассетов).
 *
 * Сервер отдаёт GET /api/v1/profiles: каталог бейджей (icon-ключ + два цвета
 * градиента) и список userId -> бейджи. Клиент рисует бейджи сам: чип со
 * скруглением и градиентом, глиф — векторный путь по ключу иконки.
 * Ответ кэшируется в PengramConfig (json + ETag), обновляется при старте
 * и раз в 6 часов. Геометрия: квадратный чип, высота задаётся местом вызова.
 */
public final class PengramBadges {

    // Бейджи — встроенная функция без отключения: ключа настройки нет намеренно.

    // Единственная точка, которую надо поменять под свой адрес сервера.
    private static final String API_BASE = "http://95.163.84.18:18080";
    private static final String API_PROFILES = "/api/v1/profiles";

    // Публичный RSA-2048 ключ сервера (SubjectPublicKeyInfo, base64 DER).
    // Приватная пара лежит только на сервере (signing-key.pem): подделать
    // подпись без неё нельзя, поэтому HTTP-транспорт не даёт MITM-инъекций.
    private static final String PUBLIC_KEY_B64 = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAv7HM3yKWqvkdWUp65GMe5DFlQXl+mK7/+MzZ2m7hwIgxYpV+XAbjhn0oPXXPcMvDkAAuHzNaXfl5BkWf6dTdP+PwQtP+I4WVNVcAVeeB2A8R2Y1g1kOG9WhRPL01QRTpIsAu7xKvoHfg8zfC9N/E6DilHm6PnT1OGfIma4XC2QAfgiTFPAR4/5cZZg5NGI/NuCQEheLgmEwfF2hAR4b1wrX8acr7dLPjiVFfgz5FJbslGAUCEu6150P3m3LbaPIZy275bD4wv1BJxwKM89We/yM85ks/m3BzMUkbpKVnVkn72etsEeL0H8FxOdvtW7QTRBom6/b7dp6kacp27kuxLQIDAQAB";
    private static final String SIGNATURE_HEADER = "X-Pengram-Badges-Signature";

    private static final String STORAGE_JSON = "pengramBadgesJson";
    private static final String STORAGE_ETAG = "pengramBadgesEtag";
    private static final String STORAGE_SIGNATURE = "pengramBadgesSignature";
    private static final String STORAGE_FETCH_AT = "pengramBadgesFetchAt";
    private static final long MIN_REFRESH_INTERVAL_MS = 60_000L;
    private static final int MAX_PAYLOAD = 512 * 1024;

    public static class BadgeDef {
        public final String id;
        public final String icon;
        public final int color;
        public final int color2;

        BadgeDef(String id, String icon, int color, int color2) {
            this.id = id;
            this.icon = icon;
            this.color = color;
            this.color2 = color2;
        }
    }

    private static volatile Map<Long, List<BadgeDef>> profilesMap = Collections.emptyMap();
    private static final AtomicBoolean fetching = new AtomicBoolean(false);
    private static final Map<String, Drawable> chipCache = new HashMap<>();

    private PengramBadges() {
    }

    public static void init() {
        loadCached();
        maybeRefresh();
    }

    /** Лёгкая проверка свежести: не чаще раза в минуту, дальше — ETag/304. */
    public static void maybeRefresh() {
        final long lastFetch = parseLong(PengramConfig.getStringValue(STORAGE_FETCH_AT, "0"));
        if (System.currentTimeMillis() - lastFetch > MIN_REFRESH_INTERVAL_MS) {
            refreshAsync();
        }
    }

    private static void loadCached() {
        final String json = PengramConfig.getStringValue(STORAGE_JSON, "");
        if (TextUtils.isEmpty(json)) {
            return;
        }
        // Кэш проверяем так же строго, как сеть: подпись не сошлась — не верим.
        final String signature = PengramConfig.getStringValue(STORAGE_SIGNATURE, "");
        if (!verifySignature(json.getBytes(StandardCharsets.UTF_8), signature)) {
            PengramConfig.setStringValue(STORAGE_JSON, "");
            PengramConfig.setStringValue(STORAGE_SIGNATURE, "");
            PengramConfig.setStringValue(STORAGE_ETAG, "");
            return;
        }
        applyPayload(json);
    }

    public static List<BadgeDef> getBadges(long userId) {
        if (userId <= 0) {
            return Collections.emptyList();
        }
        final List<BadgeDef> badges = profilesMap.get(userId);
        return badges != null ? badges : Collections.emptyList();
    }

    public static boolean hasBadges(long userId) {
        return !getBadges(userId).isEmpty();
    }

    /** Полная ширина ряда бейджей в px (0, если бейджей нет). */
    public static int getWidthPx(long userId, int heightPx) {
        final int count = getBadges(userId).size();
        if (count == 0 || heightPx <= 0) {
            return 0;
        }
        return count * heightPx + (count - 1) * AndroidUtilities.dp(3);
    }

    /**
     * Оборачивает базовый drawable (verified/scam/mute) так, чтобы бейджи
     * рисовались сразу после него, а intrinsicWidth учитывал обе части.
     * Если бейджей нет — возвращает base как есть. Фильтр цвета применяется
     * только к базе: фирменные цвета бейджей не тонируются.
     */
    public static Drawable createComposite(Drawable base, long userId, int heightPx) {
        final List<BadgeDef> badges = getBadges(userId);
        if (badges.isEmpty()) {
            return base;
        }
        final ArrayList<Drawable> chips = new ArrayList<>(badges.size());
        for (BadgeDef def : badges) {
            chips.add(createChip(def, heightPx));
        }
        return new CompositeDrawable(base, chips, AndroidUtilities.dp(3));
    }

    /** Базовый drawable из композита (для instanceof-проверок вызывающего кода). */
    public static Drawable unwrapBase(Drawable drawable) {
        if (drawable instanceof CompositeDrawable) {
            return ((CompositeDrawable) drawable).base;
        }
        return drawable;
    }

    /** Рисует ряд бейджей слева направо от (x, y) — для мест с ручной отрисовкой. */
    public static int drawBadges(Canvas canvas, long userId, float x, float y, int heightPx) {
        final List<BadgeDef> badges = getBadges(userId);
        int consumed = 0;
        for (int i = 0; i < badges.size(); i++) {
            if (i > 0) {
                consumed += AndroidUtilities.dp(3);
            }
            final Drawable chip = createChip(badges.get(i), heightPx);
            chip.setBounds((int) (x + consumed), (int) y, (int) (x + consumed + heightPx), (int) (y + heightPx));
            chip.draw(canvas);
            consumed += heightPx;
        }
        return consumed;
    }

    private static Drawable createChip(BadgeDef def, int heightPx) {
        final String key = def.id + '@' + heightPx;
        synchronized (chipCache) {
            Drawable chip = chipCache.get(key);
            if (chip == null) {
                chip = new ChipDrawable(def, heightPx);
                chipCache.put(key, chip);
            }
            return chip;
        }
    }

    // --- сеть --------------------------------------------------------------

    public static void refreshAsync() {
        if (!fetching.compareAndSet(false, true)) {
            return;
        }
        final Thread thread = new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                final URL url = new URL(API_BASE + API_PROFILES);
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(15000);
                connection.setRequestProperty("User-Agent", "PengramBadges/1");
                connection.setRequestProperty("Accept", "application/json");
                final String etag = PengramConfig.getStringValue(STORAGE_ETAG, "");
                if (!TextUtils.isEmpty(etag)) {
                    connection.setRequestProperty("If-None-Match", etag);
                }
                final int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    PengramConfig.setStringValue(STORAGE_FETCH_AT, String.valueOf(System.currentTimeMillis()));
                } else if (code == HttpURLConnection.HTTP_OK) {
                    final byte[] bodyBytes = readBodyBytes(connection.getInputStream());
                    final String signature = connection.getHeaderField(SIGNATURE_HEADER);
                    // Fail-closed: без валидной подписи сервера payload не
                    // применяется и не кэшируется.
                    if (bodyBytes.length > 0 && verifySignature(bodyBytes, signature)) {
                        final String body = new String(bodyBytes, StandardCharsets.UTF_8);
                        if (applyPayload(body)) {
                            PengramConfig.setStringValue(STORAGE_JSON, body);
                            PengramConfig.setStringValue(STORAGE_SIGNATURE, signature != null ? signature : "");
                            final String newEtag = connection.getHeaderField("ETag");
                            PengramConfig.setStringValue(STORAGE_ETAG, newEtag != null ? newEtag : "");
                            PengramConfig.setStringValue(STORAGE_FETCH_AT, String.valueOf(System.currentTimeMillis()));
                            synchronized (chipCache) {
                                chipCache.clear();
                            }
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                        }
                    } else {
                        FileLog.e("PengramBadges: rejected unsigned payload");
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
                fetching.set(false);
            }
        }, "PengramBadges");
        thread.setDaemon(true);
        thread.start();
    }

    private static byte[] readBodyBytes(InputStream in) throws Exception {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > MAX_PAYLOAD) {
                break;
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static boolean verifySignature(byte[] data, String signatureB64) {
        if (data == null || TextUtils.isEmpty(signatureB64)) {
            return false;
        }
        try {
            final java.security.PublicKey publicKey = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT)));
            final Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(publicKey);
            signature.update(data);
            return signature.verify(Base64.decode(signatureB64, Base64.DEFAULT));
        } catch (Exception e) {
            return false;
        }
    }

    /** Парсит payload сервера в снапшот словарей; true при успехе. */
    private static boolean applyPayload(String json) {
        try {
            final JSONObject root = new JSONObject(json);
            final JSONObject badgesObj = root.optJSONObject("badges");
            final Map<String, BadgeDef> catalog = new HashMap<>();
            if (badgesObj != null) {
                final java.util.Iterator<String> ids = badgesObj.keys();
                while (ids.hasNext()) {
                    final String id = ids.next();
                    final JSONObject def = badgesObj.optJSONObject(id);
                    if (def == null) {
                        continue;
                    }
                    final String icon = def.optString("icon", id);
                    catalog.put(id, new BadgeDef(id, icon,
                            parseColor(def.optString("color", ""), icon, false),
                            parseColor(def.optString("color2", ""), icon, true)));
                }
            }
            final JSONArray profiles = root.optJSONArray("profiles");
            final Map<Long, List<BadgeDef>> map = new HashMap<>();
            if (profiles != null) {
                for (int i = 0; i < profiles.length(); i++) {
                    final JSONObject entry = profiles.optJSONObject(i);
                    if (entry == null) {
                        continue;
                    }
                    final long userId = entry.optLong("userId", 0);
                    if (userId <= 0) {
                        continue;
                    }
                    final ArrayList<BadgeDef> defs = new ArrayList<>();
                    final JSONArray badges = entry.optJSONArray("badges");
                    if (badges != null) {
                        for (int j = 0; j < badges.length() && defs.size() < 8; j++) {
                            final BadgeDef def = catalog.get(badges.optString(j, ""));
                            if (def != null) {
                                defs.add(def);
                            }
                        }
                    }
                    if (defs.isEmpty()) {
                        final BadgeDef single = catalog.get(entry.optString("badge", ""));
                        if (single != null) {
                            defs.add(single);
                        }
                    }
                    if (!defs.isEmpty()) {
                        map.put(userId, Collections.unmodifiableList(defs));
                    }
                }
            }
            profilesMap = Collections.unmodifiableMap(map);
            return true;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    private static int parseColor(String value, String icon, boolean second) {
        if (!TextUtils.isEmpty(value)) {
            try {
                return Color.parseColor(value);
            } catch (Exception ignore) {
            }
        }
        switch (icon == null ? "" : icon) {
            case "gem":
                return second ? 0xFF818CF8 : 0xFF22D3EE;
            case "shield":
                return second ? 0xFF10B981 : 0xFF34D399;
            case "crown":
                return second ? 0xFFF59E0B : 0xFFFACC15;
            case "bolt":
                return second ? 0xFFEF4444 : 0xFFFB923C;
            case "spark":
            default:
                return second ? 0xFF38BDF8 : 0xFF7C5CFF;
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return 0;
        }
    }

    // --- отрисовка: чип с градиентом и векторным глифом ---------------------

    private static final Map<String, Path> glyphPaths = new HashMap<>();

    private static Path glyphPath(String icon) {
        synchronized (glyphPaths) {
            Path path = glyphPaths.get(icon);
            if (path != null) {
                return path;
            }
            path = new Path();
            switch (icon == null ? "" : icon) {
                case "gem":
                    path.moveTo(7.5f, 3f);
                    path.lineTo(16.5f, 3f);
                    path.lineTo(21f, 9f);
                    path.lineTo(12f, 21f);
                    path.lineTo(3f, 9f);
                    path.close();
                    break;
                case "shield":
                    path.moveTo(12f, 2.5f);
                    path.lineTo(19.5f, 5f);
                    path.lineTo(19.5f, 11.5f);
                    path.cubicTo(19.5f, 16.3f, 16.4f, 19.6f, 12f, 21.5f);
                    path.cubicTo(7.6f, 19.6f, 4.5f, 16.3f, 4.5f, 11.5f);
                    path.lineTo(4.5f, 5f);
                    path.close();
                    break;
                case "crown":
                    path.moveTo(3.5f, 17.5f);
                    path.lineTo(4.8f, 7.5f);
                    path.lineTo(9.2f, 12f);
                    path.lineTo(12f, 5.5f);
                    path.lineTo(14.8f, 12f);
                    path.lineTo(19.2f, 7.5f);
                    path.lineTo(20.5f, 17.5f);
                    path.close();
                    path.moveTo(5.5f, 20.2f);
                    path.lineTo(18.5f, 20.2f);
                    path.lineTo(18.5f, 21.2f);
                    path.lineTo(5.5f, 21.2f);
                    path.close();
                    break;
                case "bolt":
                    path.moveTo(13.2f, 2f);
                    path.lineTo(4.6f, 13.8f);
                    path.lineTo(11f, 13.8f);
                    path.lineTo(9.3f, 22f);
                    path.lineTo(19.4f, 9.6f);
                    path.lineTo(13f, 9.6f);
                    path.close();
                    break;
                case "spark":
                default:
                    path.moveTo(12f, 1.5f);
                    path.cubicTo(13f, 7f, 17f, 11f, 22.5f, 12f);
                    path.cubicTo(17f, 13f, 13f, 17f, 12f, 22.5f);
                    path.cubicTo(11f, 17f, 7f, 13f, 1.5f, 12f);
                    path.cubicTo(7f, 11f, 11f, 7f, 12f, 1.5f);
                    path.close();
                    break;
            }
            glyphPaths.put(icon, path);
            return path;
        }
    }

    private static class ChipDrawable extends Drawable {
        private final BadgeDef def;
        private final int heightPx;
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint facetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private LinearGradient gradient;
        private int gradientW;
        private int gradientH;
        private int alpha = 255;

        ChipDrawable(BadgeDef def, int heightPx) {
            this.def = def;
            this.heightPx = heightPx;
            glyphPaint.setStyle(Paint.Style.FILL);
            glyphPaint.setColor(0xFFFFFFFF);
            facetPaint.setStyle(Paint.Style.STROKE);
            facetPaint.setStrokeWidth(1.1f);
            facetPaint.setColor(0x66FFFFFF);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(1f);
            strokePaint.setColor(0x40FFFFFF);
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect bounds = getBounds();
            final int w = bounds.width();
            final int h = bounds.height();
            if (w <= 0 || h <= 0) {
                return;
            }
            if (gradient == null || gradientW != w || gradientH != h) {
                // Градиент в локальных координатах: чип кэшируется и ездит
                // по экрану — абсолютные координаты дали бы сдвиг цвета.
                gradient = new LinearGradient(0, 0, w, h, def.color, def.color2, Shader.TileMode.CLAMP);
                gradientW = w;
                gradientH = h;
            }
            backgroundPaint.setShader(gradient);
            final float radius = h * 0.34f;
            canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.drawRoundRect(0, 0, w, h, radius, radius, backgroundPaint);
            canvas.restore();
            strokePaint.setAlpha(alpha);
            canvas.drawRoundRect(bounds.left + 0.5f, bounds.top + 0.5f, bounds.right - 0.5f, bounds.bottom - 0.5f, radius, radius, strokePaint);

            final float glyphBox = h * 0.68f;
            final float scale = glyphBox / 24f;
            final float cx = bounds.left + w / 2f;
            final float cy = bounds.top + h / 2f;
            canvas.save();
            canvas.translate(cx - 12f * scale, cy - 12f * scale);
            canvas.scale(scale, scale);
            glyphPaint.setAlpha(alpha);
            facetPaint.setAlpha(alpha);
            final Path glyph = glyphPath(def.icon);
            canvas.drawPath(glyph, glyphPaint);
            if ("gem".equals(def.icon)) {
                canvas.drawLine(3f, 9f, 21f, 9f, facetPaint);
                canvas.drawLine(7.5f, 3f, 12f, 9f, facetPaint);
                canvas.drawLine(16.5f, 3f, 12f, 9f, facetPaint);
                canvas.drawLine(12f, 9f, 12f, 21f, facetPaint);
            } else if ("shield".equals(def.icon)) {
                final Paint inner = facetPaint;
                inner.setStyle(Paint.Style.FILL);
                inner.setColor(def.color);
                final Path diamond = new Path();
                diamond.moveTo(12f, 8f);
                diamond.lineTo(15f, 12f);
                diamond.lineTo(12f, 16f);
                diamond.lineTo(9f, 12f);
                diamond.close();
                canvas.drawPath(diamond, inner);
                inner.setStyle(Paint.Style.STROKE);
                inner.setColor(0x66FFFFFF);
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            backgroundPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            backgroundPaint.setColorFilter(colorFilter);
            glyphPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return heightPx;
        }

        @Override
        public int getIntrinsicHeight() {
            return heightPx;
        }

        @Override
        public Drawable mutate() {
            return this;
        }
    }

    /** База (verified/scam/mute) + бейджи следом; ширина — сумма частей. */
    private static class CompositeDrawable extends Drawable implements Drawable.Callback {
        private final Drawable base;
        private final List<Drawable> chips;
        private final int gapPx;
        private int alpha = 255;

        CompositeDrawable(Drawable base, List<Drawable> chips, int gapPx) {
            this.base = base;
            this.chips = chips;
            this.gapPx = gapPx;
            if (base != null) {
                base.setCallback(this);
            }
            for (Drawable chip : chips) {
                chip.setCallback(this);
            }
        }

        private int baseWidth() {
            if (base == null) {
                return 0;
            }
            final int w = base.getIntrinsicWidth();
            return w > 0 ? w : 0;
        }

        private int baseHeight() {
            if (base == null) {
                return 0;
            }
            final int h = base.getIntrinsicHeight();
            return h > 0 ? h : 0;
        }

        @Override
        public int getIntrinsicWidth() {
            int width = baseWidth();
            for (Drawable chip : chips) {
                if (width > 0) {
                    width += gapPx;
                }
                width += Math.max(0, chip.getIntrinsicWidth());
            }
            return width;
        }

        @Override
        public int getIntrinsicHeight() {
            int height = baseHeight();
            for (Drawable chip : chips) {
                height = Math.max(height, chip.getIntrinsicHeight());
            }
            return height;
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect bounds = getBounds();
            final int totalW = getIntrinsicWidth();
            final int totalH = getIntrinsicHeight();
            if (totalW <= 0 || totalH <= 0) {
                return;
            }
            final boolean rtl = LocaleController.isRTL;
            final int startX = rtl ? bounds.right - totalW : bounds.left;
            final int top = bounds.top + (bounds.height() - totalH) / 2;

            int x = rtl ? bounds.right : startX;
            if (base != null && baseWidth() > 0) {
                final int bw = baseWidth();
                final int bh = baseHeight();
                final int bx = rtl ? x - bw : x;
                final int by = top + (totalH - bh) / 2;
                base.setBounds(bx, by, bx + bw, by + bh);
                base.draw(canvas);
                x += rtl ? -(bw + gapPx) : bw + gapPx;
            }
            for (Drawable chip : chips) {
                final int cw = Math.max(0, chip.getIntrinsicWidth());
                final int ch = Math.max(0, chip.getIntrinsicHeight());
                final int cx = rtl ? x - cw : x;
                final int cy = top + (totalH - ch) / 2;
                chip.setBounds(cx, cy, cx + cw, cy + ch);
                chip.draw(canvas);
                x += rtl ? -(cw + gapPx) : cw + gapPx;
            }
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            if (base != null) {
                base.setAlpha(alpha);
            }
            for (Drawable chip : chips) {
                chip.setAlpha(alpha);
            }
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            // Только база: цвета бейджей фирменные и не тонируются.
            if (base != null) {
                base.setColorFilter(colorFilter);
            }
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        // setCallback в Drawable финальный: дети указывают колбэком этот
        // композит (см. конструктор), а композит получает колбэк владельца
        // сам, когда его ставят в SimpleTextView — цепочка цела и без override.

        @Override
        public void invalidateDrawable(Drawable who) {
            invalidateSelf();
        }

        @Override
        public void scheduleDrawable(Drawable who, Runnable what, long when) {
            final Drawable.Callback callback = getCallback();
            if (callback != null) {
                callback.scheduleDrawable(who, what, when);
            }
        }

        @Override
        public void unscheduleDrawable(Drawable who, Runnable what) {
            final Drawable.Callback callback = getCallback();
            if (callback != null) {
                callback.unscheduleDrawable(who, what);
            }
        }
    }
}
