package org.telegram.ui.Components;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PengramConfig;

/**
 * Единственный рисовальщик подложки островка-шапки плеера.
 *
 * Реальная полоса в FragmentContextView и живое превью в настройках
 * (PengramIslandPreviewView) рисуют подложку одним этим классом — превью
 * не может врать, потому что второй копии логики просто не существует.
 * Обложка приходит готовой (уменьшена и размыта один раз на трек в фоне);
 * здесь на кадр — один drawBitmap центр-кропом по матрице.
 */
public class PengramIslandPainter {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();

    private LinearGradient coverGradient;
    private int coverGradientH;
    private int coverGradientC1;
    private int coverGradientC2;

    private LinearGradient themeGradient;
    private int themeGradientW;
    private int themeGradientSurface;
    private int themeGradientAccent;

    private LinearGradient sheen;
    private int sheenH;

    /**
     * Подложка всей полосы целиком (от края до края), стиль — настройка
     * «Островок со строкой песни». color1/color2 — тона обложки, уже
     * приглушённые к поверхности вызывающим (как в загрузке реальной обложки).
     */
    public void draw(Canvas canvas, float w, float h, int style, int surface, int accent,
                     Bitmap blurredCover, int color1, int color2) {
        if (style == PengramConfig.HEADER_ISLAND_NONE || w <= 0 || h <= 0) {
            return;
        }

        if (style == PengramConfig.HEADER_ISLAND_COVER_BLUR
                && blurredCover != null && !blurredCover.isRecycled()) {
            drawCoverBitmap(canvas, w, h, blurredCover);
            paint.setColor(ColorUtils.setAlphaComponent(surface, 138));
            canvas.drawRect(0, 0, w, h, paint);
            drawSheen(canvas, w, h);
            drawEdge(canvas, w, h, accent);
            return;
        }

        if (style == PengramConfig.HEADER_ISLAND_FROSTED
                && blurredCover != null && !blurredCover.isRecycled()) {
            // Матовое стекло: размытая обложка под тонировкой поверхности и бликом
            drawCoverBitmap(canvas, w, h, blurredCover);
            paint.setColor(ColorUtils.setAlphaComponent(surface, 96));
            canvas.drawRect(0, 0, w, h, paint);
            drawSheen(canvas, w, h);
            drawEdge(canvas, w, h, accent);
            return;
        }

        if (style == PengramConfig.HEADER_ISLAND_COVER_GRADIENT
                && color1 != 0 && color2 != 0) {
            if (coverGradient == null || coverGradientH != (int) h
                    || coverGradientC1 != color1 || coverGradientC2 != color2) {
                coverGradientH = (int) h;
                coverGradientC1 = color1;
                coverGradientC2 = color2;
                coverGradient = new LinearGradient(0, 0, 0, Math.max(1f, h),
                        color1, color2, Shader.TileMode.CLAMP);
            }
            paint.setColor(0xFFFFFFFF);
            paint.setShader(coverGradient);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            drawSheen(canvas, w, h);
            drawEdge(canvas, w, h, accent);
            return;
        }

        if (style == PengramConfig.HEADER_ISLAND_THEME) {
            if (themeGradient == null || themeGradientW != (int) w
                    || themeGradientSurface != surface || themeGradientAccent != accent) {
                themeGradientW = (int) w;
                themeGradientSurface = surface;
                themeGradientAccent = accent;
                themeGradient = new LinearGradient(0, 0, Math.max(1f, w), 0,
                        new int[]{
                                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, accent, 0.16f), 242),
                                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, accent, 0.07f), 232),
                                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, accent, 0.13f), 242)},
                        new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
            }
            paint.setColor(0xFFFFFFFF);
            paint.setShader(themeGradient);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            drawEdge(canvas, w, h, accent);
            return;
        }

        // «Стекло» (и запасной путь, пока обложка не готова): прозрачная
        // полоса — только блик и нижняя волосяная линия. Никакой заливки:
        // за стеклом — фон шапки и тема, а не чёрная плашка.
        drawSheen(canvas, w, h);
        drawEdge(canvas, w, h, accent);
    }

    /** Обложка центр-кропом на всю полосу (матрица по размерам полосы). */
    private void drawCoverBitmap(Canvas canvas, float w, float h, Bitmap cover) {
        matrix.reset();
        final float scale = Math.max(w / cover.getWidth(), h / cover.getHeight());
        matrix.postScale(scale, scale);
        matrix.postTranslate((w - cover.getWidth() * scale) / 2f, (h - cover.getHeight() * scale) / 2f);
        paint.setShader(null);
        canvas.save();
        canvas.clipRect(0, 0, w, h);
        canvas.concat(matrix);
        canvas.drawBitmap(cover, 0, 0, paint);
        canvas.restore();
    }

    private void drawSheen(Canvas canvas, float w, float h) {
        if (sheen == null || sheenH != (int) h) {
            sheenH = (int) h;
            sheen = new LinearGradient(0, 0, 0, Math.max(1f, h * 0.6f),
                    ColorUtils.setAlphaComponent(0xFFFFFFFF, 46),
                    ColorUtils.setAlphaComponent(0xFFFFFFFF, 0), Shader.TileMode.CLAMP);
        }
        paint.setShader(sheen);
        canvas.drawRect(0, 0, w, h * 0.6f, paint);
        paint.setShader(null);
    }

    private void drawEdge(Canvas canvas, float w, float h, int accent) {
        paint.setColor(ColorUtils.setAlphaComponent(accent, 70));
        canvas.drawRect(0, h - AndroidUtilities.dp(1), w, h, paint);
    }

    /** Два тона обложки для градиента: средние цвета верхней и нижней половин кадра. */
    public static int[] sampleCoverColors(Bitmap bitmap) {
        final int w = bitmap.getWidth();
        final int h = bitmap.getHeight();
        long r1 = 0, g1 = 0, b1 = 0, n1 = 0;
        long r2 = 0, g2 = 0, b2 = 0, n2 = 0;
        for (int y = 0; y < h; y += 3) {
            final boolean top = y < h / 2;
            for (int x = 0; x < w; x += 3) {
                final int c = bitmap.getPixel(x, y);
                if (top) {
                    r1 += Color.red(c);
                    g1 += Color.green(c);
                    b1 += Color.blue(c);
                    n1++;
                } else {
                    r2 += Color.red(c);
                    g2 += Color.green(c);
                    b2 += Color.blue(c);
                    n2++;
                }
            }
        }
        final int color1 = n1 > 0 ? Color.rgb((int) (r1 / n1), (int) (g1 / n1), (int) (b1 / n1)) : 0;
        final int color2 = n2 > 0 ? Color.rgb((int) (r2 / n2), (int) (g2 / n2), (int) (b2 / n2)) : 0;
        return new int[]{color1, color2};
    }
}
