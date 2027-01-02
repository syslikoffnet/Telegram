package org.telegram.messenger;
import org.telegram.tlgen.*;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.SimpleTextView;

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

    // Публичный RSA-2048 ключ (SubjectPublicKeyInfo, base64 DER) — якорь
    // проверки подписи. Приватная пара живёт только на сервере бота
    // (signing-key.pem): подделать payload без неё нельзя. Ключ из
    // заголовка ротации (сервер мог сгенерировать свою пару при
    // установке) проверяется раньше этого — см. STORAGE_PUBLIC_KEY.
    private static final String PUBLIC_KEY_B64 = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA01QkRP7OR8Q+p0XMOuljkitS7xjPegn/yf4c4QYuKLtOmeHhyhRc3yuMT0JMHw82xTCnlq6msIC4jS/1xrdjOxFg5idrnJQvL35X+aWxh5NK5frTRZsLkzOrPjFbJ94qa4cPxaorkVVtQTfldLiKCOYmmHpMhu75XJL1YOitp6OpPnBwkL0+5KOwOJ29JaZuB6oTKEv7r47YNs0IuMkz3n1D4LHQ+sNjSp5agpV3E72/NH7UIl+YAuJZfCW2slufmhhKh0K612bHpSa1MRJ+1vjPWKt/GxhsM+GuvkmBk+45rIwtCm1IVayLJkvssIvTnjqIhPsUkkqLGdZEq/oQnwIDAQAB";
    // Транспорт прямой: бот на своём VPS отдаёт подписанный payload по HTTP.
    // Подпись — заголовком (fail-closed); публичный ключ для ротации —
    // тоже заголовком, принимается только если реально проверяет payload.
    private static final String API_BASE = "http://31.76.79.216:18080";
    private static final String API_PROFILES = "/api/v1/profiles";
    private static final String SIGNATURE_HEADER = "X-Pengram-Badges-Signature";
    private static final String PUBKEY_HEADER = "X-Pengram-Badges-PublicKey";

    private static final String STORAGE_JSON = "pengramBadgesJson";
    private static final String STORAGE_SIGNATURE = "pengramBadgesSignature";
    private static final String STORAGE_ETAG = "pengramBadgesEtag";
    private static final String STORAGE_PUBLIC_KEY = "pengramBadgesPublicKey";
    private static final String STORAGE_FETCH_AT = "pengramBadgesFetchAt";
    private static final String STORAGE_UPDATED_AT = "pengramBadgesUpdatedAt";
    private static final long MIN_REFRESH_INTERVAL_MS = 60_000L;
    private static final long FETCH_STUCK_MS = 45_000L;
    private static final int MAX_PAYLOAD = 512 * 1024;

    public static class BadgeDef {
        public final String id;
        public final String icon;
        /** "icon" (глиф-картинка) или "text" (градиентная плашка с подписью). */
        public final String type;
        /** Подпись текстового бейджа/титула (для type=text). */
        public final String text;
        /** Человекочитаемое имя для каталога и подробностей. */
        public final String name;
        /** Описание для подробностей (может быть пустым). */
        public final String desc;
        public final int color;
        public final int color2;

        BadgeDef(String id, String icon, String type, String text, String name, String desc, int color, int color2) {
            this.id = id;
            this.icon = icon;
            this.type = type;
            this.text = text;
            this.name = name;
            this.desc = desc;
            this.color = color;
            this.color2 = color2;
        }

        public boolean isText() {
            return "text".equals(type) && !TextUtils.isEmpty(text);
        }

        public String displayName() {
            return !TextUtils.isEmpty(name) ? name : id;
        }
    }

    /** Расширение профиля: кастомный титул и verified-печать (как в exteraGram profiles). */
    private static class ProfileExtra {
        final boolean verified;
        final BadgeDef titleDef;
        final String title;
        final String about;

        ProfileExtra(boolean verified, BadgeDef titleDef, String about) {
            this.verified = verified;
            this.titleDef = titleDef;
            this.title = titleDef != null ? titleDef.text : null;
            this.about = about;
        }
    }

    private static volatile Map<Long, List<BadgeDef>> profilesMap = Collections.emptyMap();
    private static volatile Map<Long, ProfileExtra> profilesExtra = Collections.emptyMap();
    private static volatile Map<String, BadgeDef> catalogMap = Collections.emptyMap();
    /** Менеджеры бейджей из payload (userId): им доступно управление в приложении. */
    private static volatile List<Long> managersList = Collections.emptyList();
    /** Username бота управления из payload (без @), "" если не задан. */
    private static volatile String botUsername = "";
    private static final AtomicBoolean fetching = new AtomicBoolean(false);
    private static volatile long fetchStartedAt;
    /** updatedAt последнего применённого payload: страж от отката каталога
     *  устаревшей копией с другого транспорта (см. applyPayload). */
    private static volatile long appliedUpdatedAt;
    /** Хеш последнего применённого payload: неизменный каталог не
     *  переприменяется (без chipCache.clear и dialogsNeedReload впустую). */
    private static volatile String lastAppliedHash = "";
    private static final Map<String, Drawable> chipCache = new HashMap<>();

    private PengramBadges() {
    }

    public static void init() {
        appliedUpdatedAt = parseLong(PengramConfig.getStringValue(STORAGE_UPDATED_AT, "0"));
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
        if (userId == 0) {
            return Collections.emptyList();
        }
        final List<BadgeDef> badges = profilesMap.get(userId);
        return badges != null ? badges : Collections.emptyList();
    }

    /** Все формы одного peer id, которыми его ищут разные места клиента:
     *  бот хранит Bot API id (-100<channelId> для каналов/супергрупп), список
     *  диалогов использует ту же форму, а ProfileActivity/ChatActivity и
     *  отправители сообщений ищут по -chat.id. Регистрируем оба ключа,
     *  чтобы бейджи чатов/каналов были видны везде, а не только в диалогах. */
    private static long[] peerKeys(long peerId) {
        if (peerId >= 0) {
            return new long[]{peerId};
        }
        final long abs = -peerId;
        final String digits = Long.toString(abs);
        try {
            if (abs >= 100_000_000_000L && digits.startsWith("100")) {
                return new long[]{peerId, -Long.parseLong(digits.substring(3))};
            }
            return new long[]{peerId, -Long.parseLong("100" + digits)};
        } catch (NumberFormatException e) {
            return new long[]{peerId};
        }
    }

    /** Ряд после имени: титул → бейджи → verified-печать (порядок как в профилях экстры). */
    private static ArrayList<Drawable> rowDrawables(long userId, int heightPx) {
        final ArrayList<Drawable> out = new ArrayList<>(4);
        final ProfileExtra extra = profilesExtra.get(userId);
        if (extra != null && extra.titleDef != null) {
            out.add(createChip(extra.titleDef, heightPx));
        }
        for (BadgeDef def : getBadges(userId)) {
            out.add(createChip(def, heightPx));
        }
        if (extra != null && extra.verified) {
            out.add(createVerifiedSeal(heightPx));
        }
        return out;
    }

    public static boolean hasBadges(long userId) {
        return !getBadges(userId).isEmpty() || profilesExtra.containsKey(userId);
    }

    /** Менеджер бейджей из payload ("admins"): ему доступно управление в приложении. */
    public static boolean isBadgeManager(long userId) {
        return userId > 0 && managersList.contains(userId);
    }

    /** Username бота управления из payload (без @), "" если не задан. */
    public static String botUsername() {
        return botUsername;
    }

    /** Тап по имени в профиле открывает подробности, если есть что показать или кем управлять. */
    public static boolean shouldShowBadgesInfo(long userId) {
        return hasBadges(userId) || isBadgeManager(UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId());
    }

    /** Полная ширина ряда бейджей в px (0, если показывать нечего). */
    public static int getWidthPx(long userId, int heightPx) {
        if (heightPx <= 0) {
            return 0;
        }
        final ArrayList<Drawable> row = rowDrawables(userId, heightPx);
        if (row.isEmpty()) {
            return 0;
        }
        int width = 0;
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) {
                width += AndroidUtilities.dp(3);
            }
            width += Math.max(0, row.get(i).getIntrinsicWidth());
        }
        return width;
    }

    /**
     * Оборачивает базовый drawable (verified/scam/mute) так, чтобы бейджи
     * рисовались сразу после него, а intrinsicWidth учитывал обе части.
     * Если бейджей нет — возвращает base как есть. Фильтр цвета применяется
     * только к базе: фирменные цвета бейджей не тонируются.
     */
    public static Drawable createComposite(Drawable base, long userId, int heightPx) {
        final ArrayList<Drawable> chips = rowDrawables(userId, heightPx);
        if (chips.isEmpty()) {
            return base;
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
        final ArrayList<Drawable> row = rowDrawables(userId, heightPx);
        int consumed = 0;
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) {
                consumed += AndroidUtilities.dp(3);
            }
            final Drawable chip = row.get(i);
            final int chipW = Math.max(0, chip.getIntrinsicWidth());
            final int chipH = Math.max(0, chip.getIntrinsicHeight());
            chip.setBounds((int) (x + consumed), (int) y, (int) (x + consumed + chipW), (int) (y + chipH));
            chip.draw(canvas);
            consumed += chipW;
        }
        return consumed;
    }

    // --- сжатый ряд для ников вне профиля ---------------------------------------
    // В диалогах/сообщениях имя делит строку с премиум-статусом, verified и
    // прочими иконками: ряд бейджей ограничиваем по ширине, лишние честно
    // сворачиваем в серую плашку "+N". Verified-печать не сворачивается.

    private static ArrayList<Drawable> rowDrawablesCapped(long userId, int heightPx, int maxWidthPx) {
        final ArrayList<Drawable> full = rowDrawables(userId, heightPx);
        if (maxWidthPx <= 0 || full.isEmpty()) {
            return full;
        }
        final int gap = AndroidUtilities.dp(3);
        int total = 0;
        for (int i = 0; i < full.size(); i++) {
            if (i > 0) {
                total += gap;
            }
            total += Math.max(0, full.get(i).getIntrinsicWidth());
        }
        if (total <= maxWidthPx) {
            return full;
        }
        Drawable seal = null;
        ArrayList<Drawable> items = full;
        if (!full.isEmpty() && full.get(full.size() - 1) instanceof VerifiedSealDrawable) {
            seal = full.get(full.size() - 1);
            items = new ArrayList<>(full.subList(0, full.size() - 1));
        }
        final int sealW = seal != null ? Math.max(0, seal.getIntrinsicWidth()) + gap : 0;
        final ArrayList<Drawable> out = new ArrayList<>();
        int used = 0;
        int skipped = 0;
        for (int i = 0; i < items.size(); i++) {
            final int w = Math.max(0, items.get(i).getIntrinsicWidth());
            final int add = (out.isEmpty() ? 0 : gap) + w;
            if (used + add + sealW <= maxWidthPx) {
                out.add(items.get(i));
                used += add;
            } else {
                skipped++;
            }
        }
        if (skipped > 0) {
            final BadgeDef more = new BadgeDef("__more_" + skipped, "", "text", "+" + skipped, "", "", 0xFF64748B, 0xFF334155);
            out.add(createChip(more, heightPx));
        }
        if (seal != null) {
            out.add(seal);
        }
        return out;
    }

    /** Ширина сжатого ряда (для раскладки ников вне профиля). */
    public static int getWidthPxCapped(long userId, int heightPx, int maxWidthPx) {
        final ArrayList<Drawable> row = rowDrawablesCapped(userId, heightPx, maxWidthPx);
        int width = 0;
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) {
                width += AndroidUtilities.dp(3);
            }
            width += Math.max(0, row.get(i).getIntrinsicWidth());
        }
        return width;
    }

    /** Композит с базовым drawable и сжатым рядом бейджей (ники вне профиля). */
    public static Drawable createCompositeCapped(Drawable base, long userId, int heightPx, int maxWidthPx) {
        final ArrayList<Drawable> chips = rowDrawablesCapped(userId, heightPx, maxWidthPx);
        if (chips.isEmpty()) {
            return base;
        }
        return new CompositeDrawable(base, chips, AndroidUtilities.dp(3));
    }

    /** Рисует сжатый ряд бейджей; возвращает нарисованную ширину. */
    public static int drawBadgesCapped(Canvas canvas, long userId, float x, float y, int heightPx, int maxWidthPx) {
        final ArrayList<Drawable> row = rowDrawablesCapped(userId, heightPx, maxWidthPx);
        int consumed = 0;
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) {
                consumed += AndroidUtilities.dp(3);
            }
            final Drawable chip = row.get(i);
            final int chipW = Math.max(0, chip.getIntrinsicWidth());
            final int chipH = Math.max(0, chip.getIntrinsicHeight());
            chip.setBounds((int) (x + consumed), (int) y, (int) (x + consumed + chipW), (int) (y + chipH));
            chip.draw(canvas);
            consumed += chipW;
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

    private static Drawable createVerifiedSeal(int heightPx) {
        final String key = "verified@" + heightPx;
        synchronized (chipCache) {
            Drawable seal = chipCache.get(key);
            if (seal == null) {
                seal = new VerifiedSealDrawable(heightPx);
                chipCache.put(key, seal);
            }
            return seal;
        }
    }

    // --- подробности и управление бейджами (тап по имени в профиле) ----------

    private static void openBadgeBotCommand(Context context, long userId, String badgeId, boolean grant) {
        try {
            final String url = "https://t.me/" + botUsername + "?start=" + (grant ? "badge_grant_" : "badge_revoke_") + userId + "_" + badgeId;
            final Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static TextView sheetText(Context context, Theme.ResourcesProvider provider, String text, int sizeSp, int colorKey, boolean bold) {
        final TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sizeSp);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        view.setTextColor(Theme.getColor(colorKey, provider));
        return view;
    }

    private static LinearLayout badgeRow(Context context, Theme.ResourcesProvider provider, BadgeDef def, String name, String subtitle, boolean granted, boolean clickable, Runnable onClick) {
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, AndroidUtilities.dp(7), 0, AndroidUtilities.dp(7));
        if (clickable) {
            final android.util.TypedValue out = new android.util.TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true)) {
                row.setBackgroundResource(out.resourceId);
            }
            row.setOnClickListener(v -> onClick.run());
        }
        final ImageView icon = new ImageView(context);
        icon.setImageDrawable(createChip(def, AndroidUtilities.dp(25)));
        final LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, AndroidUtilities.dp(25));
        iconParams.setMargins(0, 0, AndroidUtilities.dp(12), 0);
        row.addView(icon, iconParams);

        final LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(sheetText(context, provider, name, 16, Theme.key_windowBackgroundWhiteBlackText, false));
        if (!TextUtils.isEmpty(subtitle)) {
            texts.addView(sheetText(context, provider, subtitle, 13, Theme.key_windowBackgroundWhiteGrayText2, false));
        }
        final LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(
                0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(texts, textsParams);

        if (clickable) {
            final TextView state = sheetText(context, provider, granted ? "✓" : "+",
                    20, Theme.key_windowBackgroundWhiteGrayText2, true);
            state.setTextColor(granted ? 0xFF2ECC71 : state.getCurrentTextColor());
            row.addView(state);
        }
        return row;
    }

    /**
     * Лист бейджей пользователя: титул и бейджи с описаниями. Менеджеру
     * (payload "admins") вместо просмотра — переключатели каталога:
     * действие уходит боту диплинком ?start=badge_grant_.../badge_revoke_...
     * (бот сам проверяет, что отправитель — админ).
     */
    public static void showBadgesInfoSheet(BaseFragment fragment, long targetUserId) {
        showBadgesInfoSheet(fragment.getContext(), fragment.getResourceProvider(), targetUserId);
    }

    public static void showBadgesInfoSheet(Context context, Theme.ResourcesProvider provider, long targetUserId) {
        if (context == null) {
            return;
        }
        final long viewerId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        final boolean manageable = isBadgeManager(viewerId) && targetUserId != viewerId && !TextUtils.isEmpty(botUsername);
        final boolean own = targetUserId == viewerId;
        final ProfileExtra extra = profilesExtra.get(targetUserId);
        final List<BadgeDef> ownBadges = getBadges(targetUserId);
        final boolean hasAbout = extra != null && !TextUtils.isEmpty(extra.about);
        final boolean hasAnything = !ownBadges.isEmpty() || (extra != null && (extra.titleDef != null || extra.verified || hasAbout));
        if (!manageable && !own && !hasAnything) {
            // Нечего показывать — лист не открываем вовсе (без заглушки "бейджей нет")
            return;
        }

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        final int pad = AndroidUtilities.dp(20);
        root.setPadding(pad, AndroidUtilities.dp(18), pad, AndroidUtilities.dp(14));

        final TextView header = sheetText(context, provider,
                manageable ? "Управление бейджами" : (own ? "Мои бейджи" : "Бейджи пользователя"),
                18, Theme.key_windowBackgroundWhiteBlackText, true);
        root.addView(header);
        if (manageable) {
            final TextView hint = sheetText(context, provider,
                    "Нажмите, чтобы выдать или снять бейдж — выполнит бот @" + botUsername,
                    13, Theme.key_windowBackgroundWhiteGrayText2, false);
            hint.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(6));
            root.addView(hint);
        }

        final BottomSheet[] sheetHolder = new BottomSheet[1];

        if (hasAbout) {
            final TextView about = sheetText(context, provider, extra.about, 14, Theme.key_windowBackgroundWhiteGrayText2, false);
            about.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(8));
            root.addView(about);
        }
        if (extra != null && extra.titleDef != null) {
            root.addView(badgeRow(context, provider, extra.titleDef, extra.title, "Кастомный титул", true, false, () -> {}));
        }
        final ArrayList<BadgeDef> catalog = new ArrayList<>(catalogMap.values());
        catalog.sort((a, b) -> a.id.compareTo(b.id));

        if (manageable) {
            for (final BadgeDef def : catalog) {
                final boolean granted = ownBadges.contains(def);
                root.addView(badgeRow(context, provider, def, def.displayName(), def.desc, granted, true, () -> {
                    if (sheetHolder[0] != null) {
                        sheetHolder[0].dismiss();
                    }
                    openBadgeBotCommand(context, targetUserId, def.id, !granted);
                }));
            }
        } else {
            for (final BadgeDef def : ownBadges) {
                root.addView(badgeRow(context, provider, def, def.displayName(), def.desc, true, false, () -> {}));
            }
            // Свой профиль с описанием (about) каталог целиком не перечисляем — он там не нужен
            if (own && !catalog.isEmpty() && !hasAbout) {
                final TextView allHeader = sheetText(context, provider, "Все бейджи каталога",
                        14, Theme.key_windowBackgroundWhiteGrayText2, true);
                allHeader.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(2));
                root.addView(allHeader);
                for (final BadgeDef def : catalog) {
                    root.addView(badgeRow(context, provider, def, def.displayName(), def.desc, ownBadges.contains(def), false, () -> {}));
                }
            }
        }

        final BottomSheet.Builder builder = new BottomSheet.Builder(context, false, provider);
        builder.setCustomView(root);
        final BottomSheet sheet = builder.create();
        sheetHolder[0] = sheet;
        sheet.show();
    }

    // Тап по бейджам открывает их лист ТОЛЬКО из профиля (ProfileActivity);
    // в списках диалогов, сообщениях, шапке чата, контактах и поиске бейджи
    // не кликабельны — жест целиком остаётся у ячейки.

    // --- сеть --------------------------------------------------------------

    public static void refreshAsync() {
        final long now = System.currentTimeMillis();
        if (!fetching.compareAndSet(false, true)) {
            if (now - fetchStartedAt < FETCH_STUCK_MS) {
                return;
            }
            // Предыдущий фетч завис дольше разумного (канал может не отвечать
            // минутами): не даём одному плохому запуску убить обновления
            // бейджей до полного рестарта приложения.
            fetchStartedAt = now;
        } else {
            fetchStartedAt = now;
        }
        final Thread thread = new Thread(() -> {
            try {
                // Прямой HTTP с VPS бота: подпись заголовком, fail-closed.
                fetchFromHttp();
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                fetching.set(false);
            }
        }, "PengramBadges");
        thread.setDaemon(true);
        thread.start();
    }

    private static void fetchFromHttp() {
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
                final String newEtag = connection.getHeaderField("ETag");
                if (!applyVerifiedPayload(bodyBytes, signature, newEtag)) {
                    // Ротация ключа: сервер мог сгенерировать свою пару при
                    // установке. Публичный ключ приходит заголовком и
                    // принимается только если реально проверил этот payload.
                    final String candidateKey = connection.getHeaderField(PUBKEY_HEADER);
                    boolean rotated = false;
                    if (!TextUtils.isEmpty(candidateKey) && verifySignatureWithKey(bodyBytes, signature, candidateKey)) {
                        PengramConfig.setStringValue(STORAGE_PUBLIC_KEY, candidateKey);
                        rotated = applyVerifiedPayload(bodyBytes, signature, newEtag);
                    }
                    if (!rotated) {
                        FileLog.e("PengramBadges: rejected unsigned payload");
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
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
        // Сначала ключ, принятый из служебного канала (сервер мог
        // сгенерировать свою пару при установке), затем встроенный якорь.
        final String storedKey = PengramConfig.getStringValue(STORAGE_PUBLIC_KEY, "");
        if (!TextUtils.isEmpty(storedKey) && verifySignatureWithKey(data, signatureB64, storedKey)) {
            return true;
        }
        return verifySignatureWithKey(data, signatureB64, PUBLIC_KEY_B64);
    }

    private static boolean verifySignatureWithKey(byte[] data, String signatureB64, String publicKeyB64) {
        if (data == null || TextUtils.isEmpty(signatureB64) || TextUtils.isEmpty(publicKeyB64)) {
            return false;
        }
        try {
            final java.security.PublicKey publicKey = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.decode(publicKeyB64, Base64.DEFAULT)));
            final Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(publicKey);
            signature.update(data);
            return signature.verify(Base64.decode(signatureB64, Base64.DEFAULT));
        } catch (Exception e) {
            return false;
        }
    }

    private static String sha256Hex(byte[] data) {
        try {
            final byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(data);
            final StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** Проверка подписи + применение + кэш (транспорт — HTTP, подпись заголовком). */
    private static boolean applyVerifiedPayload(byte[] bodyBytes, String signature, String etag) {
        if (bodyBytes == null || bodyBytes.length == 0 || !verifySignature(bodyBytes, signature)) {
            return false;
        }
        // Тот же payload, что уже применён: не переприменяем (иначе каждый
        // цикл фетча чистит chipCache и дёргает dialogsNeedReload).
        final String bodyHash = sha256Hex(bodyBytes);
        if (!TextUtils.isEmpty(bodyHash) && bodyHash.equals(lastAppliedHash)) {
            PengramConfig.setStringValue(STORAGE_FETCH_AT, String.valueOf(System.currentTimeMillis()));
            return true;
        }
        final String body = new String(bodyBytes, StandardCharsets.UTF_8);
        if (!applyPayload(body)) {
            return false;
        }
        lastAppliedHash = bodyHash;
        PengramConfig.setStringValue(STORAGE_JSON, body);
        PengramConfig.setStringValue(STORAGE_SIGNATURE, signature != null ? signature : "");
        PengramConfig.setStringValue(STORAGE_ETAG, etag != null ? etag : "");
        PengramConfig.setStringValue(STORAGE_FETCH_AT, String.valueOf(System.currentTimeMillis()));
        synchronized (chipCache) {
            chipCache.clear();
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
        return true;
    }

    /** Парсит payload сервера в снапшот словарей; true при успехе. */
    private static boolean applyPayload(String json) {
        try {
            final JSONObject root = new JSONObject(json);
            final long payloadUpdatedAt = root.optLong("updatedAt", 0);
            // Анти-откат между транспортами: корень payload несёт монотонный
            // updatedAt публикации. Устаревшая копия (CDN у raw.githubusercontent
            // отдаёт файл до ~5 минут; канал может отставать от GitHub и
            // наоборот) не должна затирать уже применённый свежий каталог —
            // иначе бейджи пропадают посреди чата до следующего фетча.
            if (payloadUpdatedAt > 0 && appliedUpdatedAt > 0 && payloadUpdatedAt < appliedUpdatedAt) {
                FileLog.e("PengramBadges: ignored stale payload updatedAt=" + payloadUpdatedAt + ", applied=" + appliedUpdatedAt);
                return false;
            }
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
                            def.optString("type", "icon"),
                            def.optString("text", ""),
                            def.optString("name", ""),
                            def.optString("desc", ""),
                            parseColor(def.optString("color", ""), icon, false),
                            parseColor(def.optString("color2", ""), icon, true)));
                }
            }
            final JSONArray admins = root.optJSONArray("admins");
            final ArrayList<Long> mgrs = new ArrayList<>();
            if (admins != null) {
                for (int i = 0; i < admins.length(); i++) {
                    final long managerId = admins.optLong(i, 0);
                    if (managerId > 0) {
                        mgrs.add(managerId);
                    }
                }
            }
            managersList = Collections.unmodifiableList(mgrs);
            botUsername = root.optString("bot", "").replace("@", "").trim();
            final JSONArray profiles = root.optJSONArray("profiles");
            final Map<Long, List<BadgeDef>> map = new HashMap<>();
            final Map<Long, ProfileExtra> extraMap = new HashMap<>();
            if (profiles != null) {
                for (int i = 0; i < profiles.length(); i++) {
                    final JSONObject entry = profiles.optJSONObject(i);
                    if (entry == null) {
                        continue;
                    }
                    final long userId = entry.optLong("userId", 0);
                    if (userId == 0) {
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
                    final long[] peerKeys = peerKeys(userId);
                    if (!defs.isEmpty()) {
                        final List<BadgeDef> shared = Collections.unmodifiableList(defs);
                        for (long key : peerKeys) {
                            map.put(key, shared);
                        }
                    }
                    final String title = entry.optString("title", "");
                    final String about = entry.optString("about", "");
                    // [Pengram] verified-печать — только админам payload: престиж одного человека
                    final boolean verified = entry.optBoolean("verified", false) && mgrs.contains(userId);
                    if (!TextUtils.isEmpty(title) || verified || !TextUtils.isEmpty(about)) {
                        BadgeDef titleDef = null;
                        if (!TextUtils.isEmpty(title)) {
                            final String titleColor = entry.optString("titleColor", "");
                            final String titleColor2 = entry.optString("titleColor2", "");
                            final int c1;
                            final int c2;
                            if (!TextUtils.isEmpty(titleColor) || !TextUtils.isEmpty(titleColor2)) {
                                c1 = parseColor(titleColor, "", false);
                                c2 = parseColor(titleColor2, "", true);
                            } else if (!defs.isEmpty()) {
                                c1 = defs.get(0).color;
                                c2 = defs.get(0).color2;
                            } else {
                                c1 = 0xFF64748B;
                                c2 = 0xFF334155;
                            }
                            titleDef = new BadgeDef("__title_" + userId, "", "text", title, "", "", c1, c2);
                        }
                        final ProfileExtra extra = new ProfileExtra(verified, titleDef, about);
                        for (long key : peerKeys) {
                            extraMap.put(key, extra);
                        }
                    }
                }
            }
            profilesMap = Collections.unmodifiableMap(map);
            profilesExtra = Collections.unmodifiableMap(extraMap);
            catalogMap = Collections.unmodifiableMap(catalog);
            if (payloadUpdatedAt > appliedUpdatedAt) {
                appliedUpdatedAt = payloadUpdatedAt;
                PengramConfig.setStringValue(STORAGE_UPDATED_AT, String.valueOf(payloadUpdatedAt));
            }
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
            case "star":
            case "crown":
                return second ? 0xFFF59E0B : 0xFFFACC15;
            case "bolt":
                return second ? 0xFFEF4444 : 0xFFFB923C;
            case "fire":
                return second ? 0xFFFF3D00 : 0xFFFF9800;
            case "heart":
                return second ? 0xFFFF2D55 : 0xFFFF5C8A;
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
            // Глифы в поле 24x24, заливка, толстые силуэты: на размере
            // чипа 14-18dp контурные тонкие формы читаются как пыль.
            switch (icon == null ? "" : icon) {
                case "gem":
                    path.moveTo(6.8f, 3f);
                    path.lineTo(17.2f, 3f);
                    path.lineTo(21f, 9.5f);
                    path.lineTo(12f, 21f);
                    path.lineTo(3f, 9.5f);
                    path.close();
                    break;
                case "shield":
                    path.moveTo(12f, 2.2f);
                    path.lineTo(19.8f, 4.8f);
                    path.lineTo(19.8f, 11f);
                    path.cubicTo(19.8f, 16.8f, 16.6f, 20f, 12f, 21.8f);
                    path.cubicTo(7.4f, 20f, 4.2f, 16.8f, 4.2f, 11f);
                    path.lineTo(4.2f, 4.8f);
                    path.close();
                    break;
                case "crown":
                    path.moveTo(4f, 17.8f);
                    path.lineTo(5.2f, 7.4f);
                    path.lineTo(9.4f, 12.6f);
                    path.lineTo(12f, 4.8f);
                    path.lineTo(14.6f, 12.6f);
                    path.lineTo(18.8f, 7.4f);
                    path.lineTo(20f, 17.8f);
                    path.close();
                    path.addCircle(5.2f, 7.4f, 1.45f, Path.Direction.CW);
                    path.addCircle(12f, 4.8f, 1.55f, Path.Direction.CW);
                    path.addCircle(18.8f, 7.4f, 1.45f, Path.Direction.CW);
                    path.moveTo(4.4f, 19f);
                    path.lineTo(19.6f, 19f);
                    path.lineTo(19.6f, 21.2f);
                    path.lineTo(4.4f, 21.2f);
                    path.close();
                    break;
                case "bolt":
                    path.moveTo(13.4f, 1.6f);
                    path.lineTo(4.2f, 13.8f);
                    path.lineTo(10.9f, 13.8f);
                    path.lineTo(9f, 22.4f);
                    path.lineTo(20f, 9.7f);
                    path.lineTo(13.1f, 9.7f);
                    path.close();
                    break;
                case "star":
                    path.moveTo(12f, 2.6f);
                    path.lineTo(14.9f, 9.1f);
                    path.lineTo(21.7f, 9.6f);
                    path.lineTo(16.4f, 14.1f);
                    path.lineTo(18.1f, 20.7f);
                    path.lineTo(12f, 17f);
                    path.lineTo(5.9f, 20.7f);
                    path.lineTo(7.6f, 14.1f);
                    path.lineTo(2.3f, 9.6f);
                    path.lineTo(9.1f, 9.1f);
                    path.close();
                    break;
                case "fire":
                    path.moveTo(12f, 1.8f);
                    path.cubicTo(13f, 6.2f, 18.6f, 9.4f, 18.6f, 14.6f);
                    path.cubicTo(18.6f, 18.8f, 15.7f, 21.6f, 12f, 21.6f);
                    path.cubicTo(8.3f, 21.6f, 5.4f, 18.8f, 5.4f, 14.8f);
                    path.cubicTo(5.4f, 11.6f, 7.6f, 9.6f, 9.4f, 7.2f);
                    path.cubicTo(10f, 9.2f, 10.9f, 10.4f, 12f, 11f);
                    path.cubicTo(11.9f, 8f, 11.8f, 4.8f, 12f, 1.8f);
                    path.close();
                    break;
                case "heart":
                    path.moveTo(12f, 20.6f);
                    path.cubicTo(6.4f, 16.4f, 3f, 13.2f, 3f, 9.3f);
                    path.cubicTo(3f, 6f, 5.4f, 3.8f, 8.2f, 3.8f);
                    path.cubicTo(9.8f, 3.8f, 11.2f, 4.6f, 12f, 6f);
                    path.cubicTo(12.8f, 4.6f, 14.2f, 3.8f, 15.8f, 3.8f);
                    path.cubicTo(18.6f, 3.8f, 21f, 6f, 21f, 9.3f);
                    path.cubicTo(21f, 13.2f, 17.6f, 16.4f, 12f, 20.6f);
                    path.close();
                    break;
                case "spark":
                default:
                    path.moveTo(12f, 1.6f);
                    path.cubicTo(13.3f, 7.4f, 16.6f, 10.7f, 22.4f, 12f);
                    path.cubicTo(16.6f, 13.3f, 13.3f, 16.6f, 12f, 22.4f);
                    path.cubicTo(10.7f, 16.6f, 7.4f, 13.3f, 1.6f, 12f);
                    path.cubicTo(7.4f, 10.7f, 10.7f, 7.4f, 12f, 1.6f);
                    path.close();
                    break;
            }
            glyphPaths.put(icon, path);
            return path;
        }
    }

    private static int shiftColor(int color, float factor) {
        final int r = Math.min(255, Math.max(0, Math.round(((color >> 16) & 0xFF) * factor)));
        final int g = Math.min(255, Math.max(0, Math.round(((color >> 8) & 0xFF) * factor)));
        final int b = Math.min(255, Math.max(0, Math.round((color & 0xFF) * factor)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static class ChipDrawable extends Drawable {
        private final BadgeDef def;
        private final int heightPx;
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyphShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint facetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint facetFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float textWidthPx;
        private final float textBaselineOffset;
        private LinearGradient gradient;
        private LinearGradient glossGradient;
        private LinearGradient shadeGradient;
        private final Path clipPath = new Path();
        private int gradientW;
        private int gradientH;
        private int alpha = 255;

        ChipDrawable(BadgeDef def, int heightPx) {
            this.def = def;
            this.heightPx = heightPx;
            glyphPaint.setStyle(Paint.Style.FILL);
            glyphPaint.setColor(0xFFFFFFFF);
            glyphShadowPaint.setStyle(Paint.Style.FILL);
            glyphShadowPaint.setColor(0x40000000);
            facetPaint.setStyle(Paint.Style.STROKE);
            facetPaint.setStrokeWidth(1.25f);
            facetPaint.setColor(0x2E000000);
            facetFillPaint.setStyle(Paint.Style.FILL);
            facetFillPaint.setColor(0x24000000);
            // Тёмная рамка вместо белой: белая на светлых цветах чипа
            // (crown и т.п.) растворяется, тёмная держит силуэт везде.
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(0x2E000000);
            if (def.isText()) {
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(heightPx * 0.44f);
                textPaint.setLetterSpacing(0.06f);
                textPaint.setShadowLayer(Math.max(1f, heightPx * 0.08f), 0f, heightPx * 0.06f, 0x40000000);
                textPaint.setColor(0xFFFFFFFF);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textWidthPx = textPaint.measureText(def.text);
                final Paint.FontMetrics fm = textPaint.getFontMetrics();
                textBaselineOffset = -(fm.ascent + fm.descent) / 2f;
            } else {
                textWidthPx = 0f;
                textBaselineOffset = 0f;
            }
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
                // Градиенты в локальных координатах: чип кэшируется и ездит
                // по экрану — абсолютные координаты дали бы сдвиг цвета.
                // Цвета углублены (верх чуть светлее, низ темнее): сырые
                // пары вида жёлтый→янтарь с белым глифом выглядят бледно.
                gradient = new LinearGradient(0, 0, w, h, shiftColor(def.color, 1.03f), shiftColor(def.color2, 0.80f), Shader.TileMode.CLAMP);
                glossGradient = new LinearGradient(0, 0, 0, h * 0.55f, 0x3DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
                shadeGradient = new LinearGradient(0, h * 0.45f, 0, h, 0x00000000, 0x33000000, Shader.TileMode.CLAMP);
                clipPath.reset();
                final float clipRadius = def.isText() ? h * 0.5f : h * 0.30f;
                clipPath.addRoundRect(0, 0, w, h, clipRadius, clipRadius, Path.Direction.CW);
                gradientW = w;
                gradientH = h;
            }
            final float radius = def.isText() ? h * 0.5f : h * 0.30f;
            canvas.save();
            canvas.translate(bounds.left, bounds.top);
            // Мягкая падающая тень двумя проходами (без blur — он не везде
            // работает на аппаратном слое): тонкая, но чип больше не «лежит».
            shadowPaint.setColor(0x14000000);
            canvas.drawRoundRect(0, h * 0.075f, w, h + h * 0.075f, radius, radius, shadowPaint);
            shadowPaint.setColor(0x1E000000);
            canvas.drawRoundRect(0, h * 0.04f, w, h + h * 0.04f, radius, radius, shadowPaint);
            // База и объём: глянец сверху, затемнение снизу — в клипе чипа.
            backgroundPaint.setShader(gradient);
            canvas.drawRoundRect(0, 0, w, h, radius, radius, backgroundPaint);
            canvas.save();
            canvas.clipPath(clipPath, android.graphics.Region.Op.INTERSECT);
            glossPaint.setShader(glossGradient);
            canvas.drawRect(0, 0, w, h * 0.55f, glossPaint);
            shadePaint.setShader(shadeGradient);
            canvas.drawRect(0, h * 0.45f, w, h, shadePaint);
            canvas.restore();
            canvas.restore();

            strokePaint.setStrokeWidth(Math.max(1f, h * 0.06f));
            final float inset = strokePaint.getStrokeWidth() / 2f;
            canvas.drawRoundRect(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset, radius, radius, strokePaint);

            if (def.isText()) {
                canvas.drawText(def.text, bounds.left + w / 2f, bounds.top + h / 2f + textBaselineOffset, textPaint);
                return;
            }

            final float glyphBox = h * 0.74f;
            final float scale = glyphBox / 24f;
            final float cx = bounds.left + w / 2f;
            final float cy = bounds.top + h / 2f;
            canvas.save();
            canvas.translate(cx - 12f * scale, cy - 12f * scale);
            canvas.scale(scale, scale);
            final Path glyph = glyphPath(def.icon);
            // Тень глифа со сдвигом вниз: белый по светлому не тонет.
            canvas.save();
            canvas.translate(0f, 0.9f);
            canvas.drawPath(glyph, glyphShadowPaint);
            canvas.restore();
            canvas.drawPath(glyph, glyphPaint);
            if ("gem".equals(def.icon)) {
                canvas.drawLine(3f, 9.5f, 21f, 9.5f, facetPaint);
                canvas.drawLine(6.8f, 3f, 9.4f, 9.5f, facetPaint);
                canvas.drawLine(17.2f, 3f, 14.6f, 9.5f, facetPaint);
                canvas.drawLine(9.4f, 9.5f, 12f, 21f, facetPaint);
                canvas.drawLine(14.6f, 9.5f, 12f, 21f, facetPaint);
            } else if ("shield".equals(def.icon)) {
                // Вдавленный внутренний щит — объём вместо ромба-наклейки.
                canvas.save();
                canvas.translate(12f, 11.8f);
                canvas.scale(0.58f, 0.58f);
                canvas.translate(-12f, -11.8f);
                canvas.drawPath(glyph, facetFillPaint);
                canvas.restore();
            } else if ("crown".equals(def.icon)) {
                canvas.drawLine(4f, 17.8f, 20f, 17.8f, facetPaint);
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            backgroundPaint.setAlpha(alpha);
            glossPaint.setAlpha(alpha);
            shadePaint.setAlpha(alpha);
            shadowPaint.setAlpha(alpha);
            glyphPaint.setAlpha(alpha);
            glyphShadowPaint.setAlpha(alpha);
            facetPaint.setAlpha(alpha);
            facetFillPaint.setAlpha(alpha);
            textPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            backgroundPaint.setColorFilter(colorFilter);
            glossPaint.setColorFilter(colorFilter);
            shadePaint.setColorFilter(colorFilter);
            shadowPaint.setColorFilter(colorFilter);
            glyphPaint.setColorFilter(colorFilter);
            glyphShadowPaint.setColorFilter(colorFilter);
            facetPaint.setColorFilter(colorFilter);
            facetFillPaint.setColorFilter(colorFilter);
            textPaint.setColorFilter(colorFilter);
            strokePaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            // Текстовый бейдж — плашка по ширине подписи, иконка — квадрат.
            return def.isText() ? (int) Math.ceil(textWidthPx + heightPx * 0.84f) : heightPx;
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

    /** Verified-печать профиля (свой градиент и галочка, поле 24x24). */
    private static class VerifiedSealDrawable extends Drawable {
        private static final LinearGradient GRADIENT = new LinearGradient(0, 0, 24, 24, 0xFF3FB3F2, 0xFF1777D4, Shader.TileMode.CLAMP);
        private final int heightPx;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path sealPath = new Path();
        private final Path checkPath = new Path();

        VerifiedSealDrawable(int heightPx) {
            this.heightPx = heightPx;
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setShader(GRADIENT);
            shadowPaint.setStyle(Paint.Style.FILL);
            shadowPaint.setColor(0x33000000);
            checkPaint.setStyle(Paint.Style.STROKE);
            checkPaint.setStrokeWidth(2.2f);
            checkPaint.setStrokeCap(Paint.Cap.ROUND);
            checkPaint.setStrokeJoin(Paint.Join.ROUND);
            checkPaint.setColor(0xFFFFFFFF);
            for (int i = 0; i < 24; i++) {
                final double angle = Math.PI * 2 * i / 24 - Math.PI / 2;
                final double r = (i % 2 == 0) ? 11.1 : 9.7;
                final float x = 12f + (float) (Math.cos(angle) * r);
                final float y = 12f + (float) (Math.sin(angle) * r);
                if (i == 0) {
                    sealPath.moveTo(x, y);
                } else {
                    sealPath.lineTo(x, y);
                }
            }
            sealPath.close();
            checkPath.moveTo(8.4f, 12.5f);
            checkPath.lineTo(11f, 15.1f);
            checkPath.lineTo(15.9f, 9.7f);
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect bounds = getBounds();
            final int w = bounds.width();
            final int h = bounds.height();
            if (w <= 0 || h <= 0) {
                return;
            }
            canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(w / 24f, h / 24f);
            canvas.save();
            canvas.translate(0f, 0.8f);
            canvas.drawPath(sealPath, shadowPaint);
            canvas.restore();
            canvas.drawPath(sealPath, fillPaint);
            canvas.drawPath(checkPath, checkPaint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            shadowPaint.setAlpha(alpha);
            checkPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            shadowPaint.setColorFilter(colorFilter);
            checkPaint.setColorFilter(colorFilter);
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
