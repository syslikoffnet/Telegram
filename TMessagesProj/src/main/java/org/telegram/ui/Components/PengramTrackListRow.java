package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.PengramMusicFavorites;
import org.telegram.messenger.PengramMusicMeta;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

/**
 * Pengram: единственная строка списка треков — ею пользуются чатовое окно
 * музыки из свёрнутого плеера ({@link PengramChatMusicSheet}) и обе очереди
 * открытого плеера ({@link PengramMusicPlayerSheet}). Внешний вид ряда
 * задаётся поверхностью ({@code TRACK_LIST_MINI} / {@code TRACK_LIST_PLAYER})
 * из {@link PengramConfig#trackListStyle(int)}: высота, обложка, радиус,
 * кегль и состав строки настраиваются отдельно для каждой точки входа, а
 * превью в настройках — такие же экземпляры этого ряда.
 */
public class PengramTrackListRow extends FrameLayout {

    private final BackupImageView cover;
    private final EqualizerView equalizer;
    private final TextView title;
    private final TextView subtitle;
    private final TextView duration;
    private final ImageView heartButton;
    private final RectF rect = new RectF();
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final int surface;
    private PengramConfig.TrackListStyle style;
    private int effectiveRowHeightDp = 64;
    private int accentColor = 0xFF5FD0A0;
    private boolean active;
    private MessageObject boundMessage;
    private boolean previewMode;
    private boolean previewLiked;

    private final PengramConfig.ChangeListener configListener;

    public PengramTrackListRow(Context context, int surface) {
        super(context);
        this.surface = surface;
        // Живое применение настроек поверхности: пока список открыт (или ряд
        // висит в превью настроек), размеры и состав перечитываются сразу.
        configListener = key -> {
            if (key != null && key.startsWith(PengramConfig.trackListKey(surface, ""))) {
                applyStyle();
                if (boundMessage != null) {
                    updateHeart(boundMessage);
                }
            }
        };
        setWillNotDraw(false);

        cover = new BackupImageView(context);
        addView(cover, LayoutHelper.createFrame(dp(48), dp(48), Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

        equalizer = new EqualizerView(context);
        equalizer.setVisibility(GONE);
        addView(equalizer, LayoutHelper.createFrame(dp(48), dp(48), Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

        title = new TextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        addView(title, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP, 72, 12, 62, 0));

        subtitle = new TextView(context);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitle.setTextColor(0x8AFFFFFF);
        subtitle.setMaxLines(1);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        addView(subtitle, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP, 72, 33, 62, 0));

        heartButton = new ImageView(context);
        heartButton.setScaleType(ImageView.ScaleType.CENTER);
        heartButton.setBackground(Theme.createSelectorDrawable(0x22FFFFFF, 1, dp(16)));
        heartButton.setVisibility(GONE);
        heartButton.setOnClickListener(v -> {
            if (previewMode || boundMessage == null
                    || !PengramConfig.isPlayerFavoritesEnabled() || !heartAllowedByGates()) {
                return;
            }
            PengramMusicFavorites.toggleFavorite(boundMessage, getContext());
            updateHeart(boundMessage);
        });
        addView(heartButton, LayoutHelper.createFrame(32, 32, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 54, 0));

        duration = new TextView(context);
        duration.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        duration.setTextColor(0x8AFFFFFF);
        addView(duration, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                PengramConfig.addChangeListener(configListener);
                applyStyle();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                PengramConfig.removeChangeListener(configListener);
            }
        });
        applyStyle();
    }

    /** акцент играющего ряда задаёт хозяин (плеер — по обложке, чат — свой) */
    public void setAccentColor(int accentColor) {
        if (this.accentColor != accentColor) {
            this.accentColor = accentColor;
            title.setTextColor(active ? accentColor : 0xFFFFFFFF);
            invalidate();
        }
    }

    private boolean heartAllowedByGates() {
        if (surface == PengramConfig.TRACK_LIST_PLAYER) {
            return PengramConfig.isPlayerFavoritesEnabled();
        }
        return PengramConfig.isPlayerFavoritesEnabled() && PengramConfig.isPlayerFavShowChatList();
    }

    /** сердечко видно, только если ряд это разрешает и тумблеры включены */
    private boolean heartShown() {
        if (style.variant != PengramConfig.TRACK_LIST_FULL) {
            return false;
        }
        if (previewMode) {
            return style.favorite && PengramConfig.isPlayerFavoritesEnabled();
        }
        return style.favorite && heartAllowedByGates();
    }

    /** Перечитать стиль поверхности в геометрию ряда (вызывается при смене настроек). */
    public void applyStyle() {
        final PengramConfig.TrackListStyle fresh = PengramConfig.trackListStyle(surface);
        final boolean changed = style == null || fresh.variant != style.variant
                || fresh.rowHeightDp != style.rowHeightDp || fresh.coverDp != style.coverDp
                || fresh.coverRadiusDp != style.coverRadiusDp || fresh.titleSizeSp != style.titleSizeSp
                || fresh.subtitle != style.subtitle || fresh.duration != style.duration
                || fresh.favorite != style.favorite;
        style = fresh;
        // Дизайн задаёт структуру, стиль поверхности — размеры: компактный
        // ряд уже и ниже полного, «только названия» без обложки и второй строки.
        final boolean compact = style.variant == PengramConfig.TRACK_LIST_COMPACT;
        final boolean titles = style.variant == PengramConfig.TRACK_LIST_TITLES;
        final int effCover = titles ? 0 : compact
                ? Math.max(28, Math.min(44, style.coverDp * 2 / 3)) : style.coverDp;
        effectiveRowHeightDp = titles
                ? Math.max(36, Math.min(54, style.rowHeightDp * 2 / 3))
                : compact ? Math.max(44, Math.min(60, style.rowHeightDp * 3 / 4)) : style.rowHeightDp;
        final int effTitle = compact ? Math.max(12, style.titleSizeSp - 1) : style.titleSizeSp;
        cover.setVisibility(titles ? GONE : VISIBLE);
        final int textLeft = titles ? 16 : 12 + effCover + 12;
        final FrameLayout.LayoutParams coverLp = (FrameLayout.LayoutParams) cover.getLayoutParams();
        coverLp.width = dp(Math.max(1, effCover));
        coverLp.height = dp(Math.max(1, effCover));
        coverLp.leftMargin = dp(12);
        cover.setLayoutParams(coverLp);
        cover.setRoundRadius(dp(style.coverRadiusDp));
        final FrameLayout.LayoutParams eqLp = (FrameLayout.LayoutParams) equalizer.getLayoutParams();
        eqLp.width = coverLp.width;
        eqLp.height = coverLp.height;
        eqLp.leftMargin = dp(12);
        equalizer.setLayoutParams(eqLp);

        final int textTop = Math.max(6, (effectiveRowHeightDp - effTitle * 2 - 4) / 2);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, effTitle);
        final FrameLayout.LayoutParams titleLp = (FrameLayout.LayoutParams) title.getLayoutParams();
        if (titleLp.leftMargin != dp(textLeft) || titleLp.topMargin != dp(textTop)) {
            titleLp.leftMargin = dp(textLeft);
            titleLp.topMargin = dp(textTop);
            title.setLayoutParams(titleLp);
        }
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(10, effTitle - 2));
        subtitle.setVisibility(style.subtitle && !titles ? VISIBLE : GONE);
        final FrameLayout.LayoutParams subtitleLp = (FrameLayout.LayoutParams) subtitle.getLayoutParams();
        if (subtitleLp.leftMargin != dp(textLeft) || subtitleLp.topMargin != dp(textTop + style.titleSizeSp + 4)) {
            subtitleLp.leftMargin = dp(textLeft);
            subtitleLp.topMargin = dp(textTop + effTitle + 4);
            subtitle.setLayoutParams(subtitleLp);
        }
        duration.setVisibility(style.duration ? VISIBLE : GONE);
        updateHeartVisibility();
        if (changed) {
            requestLayout();
            invalidate();
        }
    }

    private void updateHeartVisibility() {
        final boolean show = heartShown() && (previewMode || boundMessage != null);
        heartButton.setVisibility(show ? VISIBLE : GONE);
        final int rightTextPad = dp(show ? 98 : 62);
        final FrameLayout.LayoutParams titleLp = (FrameLayout.LayoutParams) title.getLayoutParams();
        final FrameLayout.LayoutParams subtitleLp = (FrameLayout.LayoutParams) subtitle.getLayoutParams();
        if (titleLp.rightMargin != rightTextPad || subtitleLp.rightMargin != rightTextPad) {
            titleLp.rightMargin = rightTextPad;
            subtitleLp.rightMargin = rightTextPad;
            title.setLayoutParams(titleLp);
            subtitle.setLayoutParams(subtitleLp);
        }
        if (previewMode) {
            heartButton.setImageResource(previewLiked ? R.drawable.ic_pengram_heart_filled : R.drawable.ic_pengram_heart_outline);
            heartButton.setColorFilter(new PorterDuffColorFilter(previewLiked ? 0xFFFF3B5C : 0x80FFFFFF, PorterDuff.Mode.SRC_IN));
        }
    }

    private void updateHeart(MessageObject msg) {
        updateHeartVisibility();
        if (previewMode || !heartShown() || msg == null) {
            return;
        }
        final boolean liked = PengramMusicFavorites.isLiked(msg);
        heartButton.setImageResource(liked ? R.drawable.ic_pengram_heart_filled : R.drawable.ic_pengram_heart_outline);
        heartButton.setColorFilter(new PorterDuffColorFilter(liked ? 0xFFFF3B5C : 0x80FFFFFF, PorterDuff.Mode.SRC_IN));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int rowHeight = effectiveRowHeightDp;
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(rowHeight), MeasureSpec.EXACTLY));
    }

    /** привязка настоящего трека: тексты, обложка (с живой подгрузкой), эквалайзер, сердечко */
    public void setTrack(MessageObject messageObject) {
        previewMode = false;
        boundMessage = messageObject;
        final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        active = playing != null && playing.getId() == messageObject.getId()
                && playing.getDialogId() == messageObject.getDialogId();
        final String[] pair;
        if (PengramConfig.isSmartTrackRecognition()) {
            pair = PengramMusicMeta.resolveDisplayPair(messageObject);
            title.setText(pair[1]);
            subtitle.setText(pair[0]);
        } else {
            pair = new String[]{messageObject.getMusicAuthor(false), messageObject.getMusicTitle(false)};
            title.setText(pair[1]);
            subtitle.setText(pair[0]);
        }
        title.setTextColor(active ? accentColor : 0xFFFFFFFF);
        title.setTypeface(active ? AndroidUtilities.bold() : Typeface.DEFAULT);
        duration.setText(AndroidUtilities.formatShortDuration((int) messageObject.getDuration()));
        updateHeart(messageObject);

        loadCover(cover, messageObject, pair, style != null ? style.coverDp : 48,
                style != null ? style.coverRadiusDp : 10);

        final boolean playingNow = active && !MediaController.getInstance().isMessagePaused();
        equalizer.setVisibility(active && style.variant != PengramConfig.TRACK_LIST_TITLES ? VISIBLE : GONE);
        equalizer.setPlaying(playingNow);
        invalidate();
    }

    /** тот же ряд, но с образцовой начинкой — для живого превью в настройках */
    public void setPreview(String titleText, String subtitleText, String durationText,
                           Bitmap coverBitmap, boolean isActive, boolean liked) {
        previewMode = true;
        previewLiked = liked;
        boundMessage = null;
        active = isActive;
        title.setText(titleText);
        subtitle.setText(subtitleText);
        duration.setText(durationText);
        title.setTextColor(active ? accentColor : 0xFFFFFFFF);
        title.setTypeface(active ? AndroidUtilities.bold() : Typeface.DEFAULT);
        cover.setTag(null);
        if (coverBitmap != null) {
            cover.setImageDrawable(new BitmapDrawable(getResources(), coverBitmap));
        } else {
            cover.setImageDrawable(makeCoverPlaceholder(titleText + "\n" + subtitleText,
                    style != null ? style.coverRadiusDp : 10));
        }
        equalizer.setVisibility(active && style.variant != PengramConfig.TRACK_LIST_TITLES ? VISIBLE : GONE);
        equalizer.setPlaying(false); // в превью столбики статичны — без вечных перерисовок
        updateHeartVisibility();
        invalidate();
    }

    /**
     * Дизайновая заглушка обложки для треков без картинки: диагональный градиент
     * по хэшу пары автор/название (у каждого трека свой, но спокойный тон),
     * мягкие круги и мотив эквалайзера по центру. Радиус — из стиля поверхности,
     * чтобы заглушка не отличалась от настоящих обложек формой.
     */
    static Drawable makeCoverPlaceholder(String seedText, int radiusDp) {
        final int seed = seedText != null ? seedText.hashCode() : 0;
        final int hue = ((seed % 360) + 360) % 360;
        final int first = Color.HSVToColor(new float[]{hue, 0.58f, 0.64f});
        final int second = Color.HSVToColor(new float[]{(hue + 48) % 360, 0.76f, 0.28f});
        final float radius = dp(radiusDp);
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();

            @Override
            public void draw(Canvas canvas) {
                final TLGen_Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) {
                    return;
                }
                rect.set(b);
                paint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                        first, second, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, radius, radius, paint);
                paint.setShader(null);
                final float cx = rect.centerX();
                final float cy = rect.centerY();
                final float circleR = Math.min(rect.width(), rect.height()) * 0.28f;
                paint.setColor(0x24FFFFFF);
                canvas.drawCircle(cx, cy, circleR * 1.55f, paint);
                paint.setColor(0x35FFFFFF);
                canvas.drawCircle(cx, cy, circleR, paint);
                paint.setColor(0x66FFFFFF);
                canvas.drawCircle(cx, cy, Math.max(dp(2), circleR * 0.22f), paint);
                paint.setColor(0xA8FFFFFF);
                paint.setStrokeWidth(Math.max(dp(1.5f), rect.width() * 0.045f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                final float barW = Math.max(dp(1.5f), rect.width() * 0.055f);
                final float baseY = rect.bottom - rect.height() * 0.16f;
                for (int i = 0; i < 4; i++) {
                    final float x = rect.left + rect.width() * (0.31f + i * 0.13f);
                    final float h = rect.height() * (0.10f + 0.06f * ((seed >>> (i * 3)) & 3));
                    canvas.drawRoundRect(x, baseY - h, x + barW, baseY,
                            barW * 0.5f, barW * 0.5f, paint);
                }
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
                invalidateSelf();
            }

            @Override
            public void setColorFilter(ColorFilter colorFilter) {
                paint.setColorFilter(colorFilter);
                invalidateSelf();
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }

    /** Общая загрузка обложки ряда и плитки: артворк/тамбнейл, иначе заглушка + живая подгрузка. */
    static void loadCover(BackupImageView cover, MessageObject messageObject, String[] pair, int coverSize, int radiusDp) {
        cover.setTag(messageObject);
        final TLRPC.Document document = messageObject.getDocument();
        final TLRPC.PhotoSize thumb = document != null ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 90) : null;
        final ImageLocation thumbLocation = thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive
                ? ImageLocation.getForDocument(thumb, document) : null;
        final String artworkUrl = messageObject.getArtworkUrl(true);
        if (!TextUtils.isEmpty(artworkUrl)) {
            cover.setImage(ImageLocation.getForPath(artworkUrl), coverSize + "_" + coverSize, thumbLocation, null, null, 0, 1, messageObject);
        } else if (thumbLocation != null) {
            cover.setImage(null, null, thumbLocation, null, null, 0, 1, messageObject);
        } else {
            cover.setImageDrawable(makeCoverPlaceholder(
                    pair != null ? pair[0] + "\n" + pair[1] : null, radiusDp));
            // Живая обложка без чужих ключей: сначала заглушка, затем keyless-источник.
            PengramMusicMeta.fetchLiveArtwork(cover.getContext(), pair[0], pair[1], url -> {
                if (TextUtils.isEmpty(url) || cover.getTag() != messageObject) {
                    return;
                }
                cover.setImage(ImageLocation.getForPath(url), coverSize + "_" + coverSize, null, null, null, 0, 1, messageObject);
            });
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (active) {
            rect.set(dp(8), dp(3), getWidth() - dp(8), getHeight() - dp(3));
            highlightPaint.setColor(ColorUtils.setAlphaComponent(accentColor, 28));
            canvas.drawRoundRect(rect, dp(14), dp(14), highlightPaint);
        }
    }

    /** три столбика, которые скачут, пока трек играет */
    private static class EqualizerView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float[] phase = new float[]{0f, 0.35f, 0.7f};
        private boolean playing;
        private long lastTime;

        EqualizerView(Context context) {
            super(context);
            paint.setColor(0xFFFFFFFF);
            scrim.setColor(0x80000000);
        }

        void setPlaying(boolean value) {
            if (playing != value) {
                playing = value;
                lastTime = 0;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawRoundRect(rect, dp(10), dp(10), scrim);

            final long now = System.currentTimeMillis();
            final float dt = lastTime == 0 ? 0 : Math.min(60, now - lastTime) / 1000f;
            lastTime = now;

            final float barWidth = dp(3);
            final float gap = dp(3);
            final float totalWidth = barWidth * 3 + gap * 2;
            final float left = (getWidth() - totalWidth) / 2f;
            final float centerY = getHeight() / 2f;
            final float maxHeight = dp(18);
            for (int a = 0; a < 3; ++a) {
                if (playing) {
                    phase[a] += dt * (1.6f + a * 0.35f);
                }
                final float value = playing
                        ? 0.35f + 0.65f * (float) Math.abs(Math.sin(phase[a] * Math.PI))
                        : 0.35f;
                final float height = maxHeight * value;
                rect.set(left + a * (barWidth + gap), centerY - height / 2f,
                        left + a * (barWidth + gap) + barWidth, centerY + height / 2f);
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint);
            }
            if (playing && isAttachedToWindow() && isShown()) {
                postInvalidateOnAnimation();
            }
        }
    }
}
