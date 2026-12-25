package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * Живое превью островка со строкой песни: та же полоса, что рисуется в
 * шапке чата, собранная из тех же деталей, а не вторая их копия:
 * подложку рисует общий PengramIslandPainter (сэмпл обложки проходит тот же
 * блюр и те же тона, что настоящая), текст — настоящий PengramLyricsView
 * в тикер-режиме с превью-режимом, кнопки — те же drawable и те же отступы,
 * что в FragmentContextView (play слева, скорость/очередь/лайк/закрыть
 * справа, строка начинается с 37dp и упирается в те же правые кнопки).
 *
 * Обновления — по подписке на PengramConfig: любая запись настроек
 * перерисовывает превью в тот же момент, перезаход в раздел не нужен.
 * Сэмпл: длинный трек (кнопка скорости видна от 10 минут) — иначе превью
 * зависело бы от того, что играет сейчас.
 */
public class PengramIslandPreviewView extends FrameLayout {

    private static final String SAMPLE_TEXT = "и эта строка песни звучит прямо сейчас — слышишь её целиком?";
    private static final float SAMPLE_PROGRESS = 0.62f;
    /** Высота строки в настройках (UItem.asCustom(..., 84)) — запасной размер до первого замера. */
    private static final int ROW_HEIGHT_DP = 84;

    private static Bitmap sampleCover;
    private static Bitmap sampleBlurred;
    private static int sampleColor1;
    private static int sampleColor2;

    private final Theme.ResourcesProvider resourcesProvider;
    private final PengramIslandPainter painter = new PengramIslandPainter();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final View baseView;
    private final View backingView;
    private final PengramLyricsView ticker;
    private final ImageView playButton;
    private final ImageView closeButton;
    private final ImageView queueButton;
    private final ImageView likeButton;
    private final ImageView speedButton;
    private final PlayPauseDrawable playDrawable;
    private final SpeedIconDrawable speedDrawable;
    private final View progressView;

    private final PengramConfig.ChangeListener configListener = key -> refresh();

    // Снимок уже применённого состояния: refresh() по подписке приходит на
    // любую запись конфига, а пересобирать разметку и двигать лэйауты надо
    // только там, где реально что-то изменилось.
    private int lastStripPx = -1;
    private int lastTopPx = -1;
    private int lastTickerRightPx = -1;
    private boolean lastShowQueue;
    private boolean lastShowLike;
    private int lastAlpha = -1;
    private int lastStyle = -1;
    private int lastSize = -1;
    private int lastAnim = Integer.MIN_VALUE;
    private boolean lastBold;
    private boolean lastMarquee;
    private int lastAccent = Integer.MIN_VALUE;
    private int lastBase = Integer.MIN_VALUE;
    private int lastPlayColor = Integer.MIN_VALUE;
    private int lastCloseColor = Integer.MIN_VALUE;
    private boolean tickerNeedsBuild = true;

    public PengramIslandPreviewView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);

        // База под прозрачным стеклом: в чате за полосой — фон шапки, здесь —
        // тот же оконный цвет темы, что и у реальной подложки.
        baseView = new View(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                fillPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider));
                canvas.drawRect(0, 0, getWidth(), getHeight(), fillPaint);
            }
        };
        addView(baseView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP | Gravity.LEFT));

        backingView = new View(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                final int style = PengramConfig.getHeaderIslandStyle();
                if (style == PengramConfig.HEADER_ISLAND_NONE) {
                    return;
                }
                final Bitmap cover = sampleBlurredCover();
                final int surface = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
                final int accent = Theme.getColor(Theme.key_inappPlayerPerformer, resourcesProvider);
                // Тона сэмпла приглушаются к поверхности ровно как тона
                // настоящей обложки при загрузке в FragmentContextView.
                painter.draw(canvas, getWidth(), getHeight(), style, surface, accent, cover,
                        ColorUtils.blendARGB(sampleColor1, surface, 0.35f),
                        ColorUtils.blendARGB(sampleColor2, surface, 0.35f));
            }
        };
        addView(backingView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP | Gravity.LEFT));

        ticker = new PengramLyricsView(context);
        addView(ticker, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.LEFT | Gravity.TOP, 37, 0, 80, 0));

        playDrawable = new PlayPauseDrawable(16);
        playDrawable.setPause(true, false); // сэмпл «играет» — как в реальной шапке
        playButton = new ImageView(context);
        playButton.setScaleType(ImageView.ScaleType.CENTER);
        playButton.setImageDrawable(playDrawable);
        addView(playButton, LayoutHelper.createFrame(36, 36, Gravity.TOP | Gravity.LEFT, 3, 0, 0, 0));

        speedDrawable = new SpeedIconDrawable(true);
        speedDrawable.setValue(1f, false);
        speedButton = new ImageView(context);
        speedButton.setScaleType(ImageView.ScaleType.CENTER);
        speedButton.setImageDrawable(speedDrawable);
        addView(speedButton, LayoutHelper.createFrame(36, 36, Gravity.TOP | Gravity.RIGHT, 0, 0, 36, 0));

        queueButton = new ImageView(context);
        queueButton.setScaleType(ImageView.ScaleType.CENTER);
        queueButton.setImageResource(R.drawable.msg_list);
        queueButton.setPadding(dp(6), dp(6), dp(6), dp(6));
        addView(queueButton, LayoutHelper.createFrame(34, 36, Gravity.RIGHT | Gravity.TOP, 0, 0, 38, 0));

        likeButton = new ImageView(context);
        likeButton.setScaleType(ImageView.ScaleType.CENTER);
        likeButton.setImageResource(R.drawable.ic_pengram_heart_outline);
        addView(likeButton, LayoutHelper.createFrame(34, 36, Gravity.RIGHT | Gravity.TOP, 0, 0, 70, 0));

        closeButton = new ImageView(context);
        closeButton.setScaleType(ImageView.ScaleType.CENTER);
        closeButton.setImageResource(R.drawable.miniplayer_close);
        addView(closeButton, LayoutHelper.createFrame(36, 36, Gravity.RIGHT | Gravity.TOP, 0, 0, 4, 0));

        // Прогресс — как в dispatchDraw реальной шапки: поверх всего, 2dp снизу.
        progressView = new View(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                final float left = -AndroidUtilities.dpf2(1);
                final float right = getWidth() + AndroidUtilities.dpf2(1);
                final float p = left + (right - left) * SAMPLE_PROGRESS;
                final float bottom = getHeight();
                fillPaint.setColor(Theme.getColor(Theme.key_telegram_color, resourcesProvider));
                canvas.drawRoundRect(left, bottom - AndroidUtilities.dpf2(2), p, bottom,
                        AndroidUtilities.dpf2(1), AndroidUtilities.dpf2(1), fillPaint);
            }
        };
        addView(progressView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP | Gravity.LEFT));

        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                PengramConfig.addChangeListener(configListener);
                refresh();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                PengramConfig.removeChangeListener(configListener);
            }
        });
        refresh();
    }

    private static Bitmap sampleCover() {
        if (sampleCover == null || sampleCover.isRecycled()) {
            sampleCover = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(sampleCover);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(0, 0, 96, 96, 0xFF7C5CFF, 0xFFFF8A3D, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 96, 96, p);
            p.setShader(null);
            p.setColor(0x66FFFFFF);
            c.drawCircle(28, 30, 13, p);
            c.drawCircle(68, 60, 19, p);
            p.setColor(0x44FFFFFF);
            c.drawCircle(54, 22, 8, p);
        }
        return sampleCover;
    }

    /** Сэмпл обложки проходит ровно тот же путь, что настоящая: блюр 8 на 96px + тона двух половин. */
    private static Bitmap sampleBlurredCover() {
        if (sampleBlurred != null && !sampleBlurred.isRecycled()) {
            return sampleBlurred;
        }
        final Bitmap src = sampleCover();
        final int[] colors = PengramIslandPainter.sampleCoverColors(src);
        sampleColor1 = colors[0];
        sampleColor2 = colors[1];
        sampleBlurred = src.copy(Bitmap.Config.ARGB_8888, true);
        Utilities.stackBlurBitmap(sampleBlurred, 8);
        return sampleBlurred;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        refresh();
    }

    /** Применить текущие настройки: геометрию — если изменилась, текст — если изменился, цвета иконок — если изменились. */
    public void refresh() {
        final int stripDp = PengramConfig.getHeaderIslandHeight();
        final int stripPx = dp(stripDp);
        final int rowPx = getMeasuredHeight() > 0 ? getMeasuredHeight() : dp(ROW_HEIGHT_DP);
        final int topPx = Math.max(0, (rowPx - stripPx) / 2);
        final int buttonTopPx = topPx + Math.max(0, (stripPx - dp(36)) / 2);

        final boolean showQueue = PengramConfig.isMiniPlayerQueueBtn();
        final boolean showLike = PengramConfig.isPlayerFavoritesEnabled() && PengramConfig.isPlayerFavShowMiniPlayer();
        // Правая колонка — та же формула, что pengramUpdateMusicActionButtons:
        // база 36dp (закрыть), скорость 36dp, очередь и лайк по 32dp; строка
        // упирается в max(rightDp + 6, 80dp). Скорость в сэмпле видна всегда.
        int rightDp = 36 + 36;
        int queueRightPx = 0;
        if (showQueue) {
            queueRightPx = dp(rightDp);
            rightDp += 32;
        }
        int likeRightPx = 0;
        if (showLike) {
            likeRightPx = dp(rightDp);
            rightDp += 32;
        }
        final int tickerRightPx = dp(Math.max(rightDp + 6, 36 + 44));

        if (stripPx != lastStripPx || topPx != lastTopPx || tickerRightPx != lastTickerRightPx
                || showQueue != lastShowQueue || showLike != lastShowLike) {
            setStripLp(baseView, stripPx, topPx, 0);
            setStripLp(backingView, stripPx, topPx, 0);
            setStripLp(progressView, stripPx, topPx, 0);
            final FrameLayout.LayoutParams tickerLp = (FrameLayout.LayoutParams) ticker.getLayoutParams();
            tickerLp.height = stripPx;
            tickerLp.topMargin = topPx;
            tickerLp.rightMargin = tickerRightPx;
            ticker.requestLayout();
            setTopMargin(playButton, buttonTopPx);
            setTopMargin(speedButton, buttonTopPx);
            setTopMargin(closeButton, buttonTopPx);
            if (showQueue) {
                ((FrameLayout.LayoutParams) queueButton.getLayoutParams()).rightMargin = queueRightPx;
                setTopMargin(queueButton, buttonTopPx);
            }
            if (showLike) {
                ((FrameLayout.LayoutParams) likeButton.getLayoutParams()).rightMargin = likeRightPx;
                setTopMargin(likeButton, buttonTopPx);
            }
            queueButton.setVisibility(showQueue ? VISIBLE : GONE);
            likeButton.setVisibility(showLike ? VISIBLE : GONE);
            speedButton.setVisibility(VISIBLE);
            lastStripPx = stripPx;
            lastTopPx = topPx;
            lastTickerRightPx = tickerRightPx;
            lastShowQueue = showQueue;
            lastShowLike = showLike;
        }

        final int alpha = PengramConfig.getHeaderIslandAlpha();
        if (alpha != lastAlpha) {
            // Прозрачность — только подложка, как setAlpha у backing в шапке:
            // текст, кнопки и прогресс поверх неё не трогаем.
            backingView.setAlpha(alpha / 100f);
            lastAlpha = alpha;
        }
        final int style = PengramConfig.getHeaderIslandStyle();
        if (style != lastStyle) {
            backingView.invalidate();
            lastStyle = style;
        }

        final int accent = Theme.getColor(Theme.key_inappPlayerPerformer, resourcesProvider);
        final int base = Theme.getColor(Theme.key_inappPlayerTitle, resourcesProvider);
        if (accent != lastAccent || base != lastBase) {
            ticker.setColors(accent, base);
            lastAccent = accent;
            lastBase = base;
        }
        final int size = PengramConfig.getHeaderLyricsSize();
        final int animRaw = PengramConfig.getHeaderLyricsAnim();
        final boolean bold = PengramConfig.getBool(PengramConfig.KEY_HEADER_LYRICS_BOLD, false);
        final boolean marquee = PengramConfig.getBool(PengramConfig.KEY_HEADER_LYRICS_MARQUEE, true);
        if (tickerNeedsBuild || size != lastSize || animRaw != lastAnim || bold != lastBold || marquee != lastMarquee) {
            // Тот же вызов, что и настройка настоящей строки в pengramCheckTicker;
            // тень, подсветка, скорость и анимация внутри LyricsView читают
            // конфиг сами каждый кадр — пересобирается только разметка.
            final int anim = animRaw < 0 ? PengramConfig.getLyricsAnim() : animRaw;
            ticker.setTickerMode(true, size, animRaw);
            ticker.setPreview(SAMPLE_TEXT, anim, size);
            lastSize = size;
            lastAnim = animRaw;
            lastBold = bold;
            lastMarquee = marquee;
            tickerNeedsBuild = false;
        }

        final int playColor = Theme.getColor(Theme.key_inappPlayerPlayPause, resourcesProvider);
        if (playColor != lastPlayColor) {
            playButton.setColorFilter(new PorterDuffColorFilter(playColor, PorterDuff.Mode.MULTIPLY));
            lastPlayColor = playColor;
        }
        final int closeColor = Theme.getColor(Theme.key_inappPlayerClose, resourcesProvider);
        if (closeColor != lastCloseColor) {
            closeButton.setColorFilter(new PorterDuffColorFilter(closeColor, PorterDuff.Mode.MULTIPLY));
            queueButton.setColorFilter(new PorterDuffColorFilter(closeColor, PorterDuff.Mode.MULTIPLY));
            likeButton.setColorFilter(new PorterDuffColorFilter(closeColor, PorterDuff.Mode.SRC_IN));
            speedDrawable.setColor(closeColor);
            lastCloseColor = closeColor;
        }
    }

    private static void setStripLp(View view, int heightPx, int topMarginPx, int rightMarginPx) {
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
        lp.height = heightPx;
        lp.topMargin = topMarginPx;
        lp.rightMargin = rightMarginPx;
        view.requestLayout();
    }

    private static void setTopMargin(View view, int topMarginPx) {
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
        lp.topMargin = topMarginPx;
        view.requestLayout();
    }
}
