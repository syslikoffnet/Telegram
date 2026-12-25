package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * Живое превью островка со строкой песни: рисует свёрнутую шапку плеера
 * по текущим настройкам (подложка, прозрачность, высота, размер и тень
 * текста). Обложка — процедурный сэмпл, блюрится один раз и кэшируется.
 */
public class PengramIslandPreviewView extends View {

    private static Bitmap sampleCover;
    private static Bitmap sampleBlurred;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clipPath = new Path();
    private final Path trianglePath = new Path();
    private final Matrix matrix = new Matrix();
    private LinearGradient cachedGradient;
    private int cachedGradientW;
    private int cachedGradientH;
    private int cachedGradientC1;
    private int cachedGradientC2;
    private LinearGradient sheenGradient;
    private int sheenHeight;

    public PengramIslandPreviewView(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    private static Bitmap sampleCover(boolean blurred) {
        if (blurred) {
            if (sampleBlurred == null || sampleBlurred.isRecycled()) {
                sampleBlurred = sampleCover(false).copy(Bitmap.Config.ARGB_8888, true);
                Utilities.stackBlurBitmap(sampleBlurred, 6);
            }
            return sampleBlurred;
        }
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

    private void drawCoverBitmap(Canvas canvas, float w, float h) {
        final Bitmap cover = sampleCover(true);
        matrix.reset();
        final float scale = Math.max(w / cover.getWidth(), h / cover.getHeight());
        matrix.postScale(scale, scale);
        matrix.postTranslate((w - cover.getWidth() * scale) / 2f, (h - cover.getHeight() * scale) / 2f);
        canvas.save();
        canvas.concat(matrix);
        canvas.drawBitmap(cover, 0, 0, bitmapPaint);
        canvas.restore();
    }

    private void drawSheen(Canvas canvas, float x, float y, float w, float h) {
        if (sheenGradient == null || sheenHeight != (int) h) {
            sheenHeight = (int) h;
            sheenGradient = new LinearGradient(0, 0, 0, Math.max(1f, h * 0.6f),
                    ColorUtils.setAlphaComponent(0xFFFFFFFF, 46),
                    ColorUtils.setAlphaComponent(0xFFFFFFFF, 0), Shader.TileMode.CLAMP);
        }
        paint.setShader(sheenGradient);
        canvas.drawRect(x, y, x + w, y + h * 0.6f, paint);
        paint.setShader(null);
    }

    private void drawEdge(Canvas canvas, float x, float y, float w, float h, int accent) {
        paint.setColor(ColorUtils.setAlphaComponent(accent, 70));
        canvas.drawRect(x, y + h - dp(1), x + w, y + h, paint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final int style = PengramConfig.getHeaderIslandStyle();
        final float alphaMultiplier = PengramConfig.getHeaderIslandAlpha() / 100f;
        final float stripH = dp(PengramConfig.getHeaderIslandHeight());
        final float marginX = dp(14);
        final float stripW = getMeasuredWidth() - marginX * 2;
        if (stripW <= 0 || stripH <= 0) {
            return;
        }
        final float stripX = marginX;
        final float stripY = (getMeasuredHeight() - stripH) / 2f;
        rect.set(stripX, stripY, stripX + stripW, stripY + stripH);
        final float radius = stripH / 2f;
        final int surface = Theme.getColor(Theme.key_windowBackgroundWhite);
        final int accent = Theme.getColor(Theme.key_inappPlayerPerformer);
        final int textColor = Theme.getColor(Theme.key_inappPlayerTitle);

        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);

        canvas.save();
        canvas.saveLayerAlpha(null, Math.round(255 * alphaMultiplier), android.graphics.Canvas.ALL_SAVE_FLAG);
        canvas.clipPath(clipPath);
        canvas.translate(stripX, stripY);
        if (style == PengramConfig.HEADER_ISLAND_COVER_BLUR) {
            drawCoverBitmap(canvas, stripW, stripH);
            paint.setColor(ColorUtils.setAlphaComponent(surface, 138));
            canvas.drawRect(0, 0, stripW, stripH, paint);
            drawSheen(canvas, 0, 0, stripW, stripH);
        } else if (style == PengramConfig.HEADER_ISLAND_FROSTED) {
            drawCoverBitmap(canvas, stripW, stripH);
            paint.setColor(ColorUtils.setAlphaComponent(surface, 96));
            canvas.drawRect(0, 0, stripW, stripH, paint);
            drawSheen(canvas, 0, 0, stripW, stripH);
        } else if (style == PengramConfig.HEADER_ISLAND_COVER_GRADIENT) {
            final int c1 = ColorUtils.blendARGB(0xFF7C5CFF, surface, 0.35f);
            final int c2 = ColorUtils.blendARGB(0xFFFF8A3D, surface, 0.35f);
            if (cachedGradient == null || cachedGradientH != (int) stripH
                    || cachedGradientC1 != c1 || cachedGradientC2 != c2) {
                cachedGradientH = (int) stripH;
                cachedGradientC1 = c1;
                cachedGradientC2 = c2;
                cachedGradient = new LinearGradient(0, 0, 0, Math.max(1f, stripH), c1, c2, Shader.TileMode.CLAMP);
            }
            paint.setShader(cachedGradient);
            canvas.drawRect(0, 0, stripW, stripH, paint);
            paint.setShader(null);
            drawSheen(canvas, 0, 0, stripW, stripH);
        } else if (style == PengramConfig.HEADER_ISLAND_THEME) {
            if (cachedGradient == null || cachedGradientW != (int) stripW
                    || cachedGradientC1 != surface || cachedGradientC2 != accent) {
                cachedGradientW = (int) stripW;
                cachedGradientC1 = surface;
                cachedGradientC2 = accent;
                cachedGradient = new LinearGradient(0, 0, Math.max(1f, stripW), 0,
                        new int[]{
                                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, accent, 0.16f), 242),
                                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, accent, 0.07f), 232),
                                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, accent, 0.13f), 242)},
                        new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
            }
            paint.setShader(cachedGradient);
            canvas.drawRect(0, 0, stripW, stripH, paint);
            paint.setShader(null);
        }
        // GLASS: прозрачная полоса — только блик ниже; NONE: пусто (граница — пунктир после restore)
        if (style == PengramConfig.HEADER_ISLAND_GLASS) {
            drawSheen(canvas, 0, 0, stripW, stripH);
        }
        if (style != PengramConfig.HEADER_ISLAND_NONE) {
            drawEdge(canvas, 0, 0, stripW, stripH, accent);
        }
        canvas.restore();

        if (style == PengramConfig.HEADER_ISLAND_NONE) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(ColorUtils.setAlphaComponent(accent, 70));
            paint.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(4)}, 0));
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
        }

        // кнопка play слева
        final float centerY = stripY + stripH / 2f;
        final float buttonR = Math.min(dp(11), stripH * 0.34f);
        final float buttonX = stripX + dp(14) + buttonR;
        paint.setColor(ColorUtils.setAlphaComponent(accent, 46));
        canvas.drawCircle(buttonX, centerY, buttonR, paint);
        trianglePath.reset();
        trianglePath.moveTo(buttonX - buttonR * 0.34f, centerY - buttonR * 0.52f);
        trianglePath.lineTo(buttonX - buttonR * 0.34f, centerY + buttonR * 0.52f);
        trianglePath.lineTo(buttonX + buttonR * 0.62f, centerY);
        trianglePath.close();
        paint.setColor(textColor);
        canvas.drawPath(trianglePath, paint);

        // строка песни сэмплом
        final boolean bold = PengramConfig.getBool(PengramConfig.KEY_HEADER_LYRICS_BOLD, false);
        textPaint.setTypeface(bold ? AndroidUtilities.bold() : Typeface.DEFAULT);
        textPaint.setTextSize(dp(PengramConfig.getHeaderLyricsSize()));
        textPaint.setColor(textColor);
        if (PengramConfig.isHeaderLyricsShadow()) {
            textPaint.setShadowLayer(dp(2), 0, dp(1), 0x90000000);
        } else {
            textPaint.setShadowLayer(0, 0, 0, 0);
        }
        final CharSequence sample = "♪ строка песни, которая звучит прямо сейчас";
        final float avail = stripW - dp(14) * 2 - buttonR * 2 - dp(16);
        final CharSequence shown = avail > dp(40)
                ? TextUtils.ellipsize(sample, textPaint, avail, TextUtils.TruncateAt.END)
                : sample;
        final float textX = buttonX + buttonR + dp(12);
        final float baseline = centerY - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(shown, 0, shown.length(), textX, baseline, textPaint);
        textPaint.setShadowLayer(0, 0, 0, 0);

        // прогресс снизу
        paint.setColor(ColorUtils.setAlphaComponent(accent, 162));
        canvas.drawRect(stripX, stripY + stripH - dp(2), stripX + stripW * 0.62f, stripY + stripH, paint);
    }
}
