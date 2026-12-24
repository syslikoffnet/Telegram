package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;

import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

/**
 * Pengram: живое превью оформления текста песни в настройках.
 *
 * Рисует три образцовые строки именно теми параметрами, которыми их рисует
 * настоящий плеер (размер, приглушение неактивных строк, жирность, тень,
 * выравнивание): крутишь слайдер ниже — образец перерисовывается сразу.
 */
public class PengramLyricsPreviewView extends View {

    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public PengramLyricsPreviewView(Context context) {
        super(context);
    }

    public void update() {
        requestLayout();
        invalidate();
    }

    private float lineHeight() {
        return dp(Math.max(14, Math.min(40, PengramConfig.getLyricsSize()))) * 1.45f;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int height = (int) (lineHeight() * 3 + dp(28));
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int width = getMeasuredWidth();
        if (width <= 0) {
            return;
        }
        // фон — как у карточки плеера, чтобы образец читался в контексте
        backgroundPaint.setColor(Theme.getColor(Theme.key_dialogBackground));
        canvas.drawRect(0, 0, width, getMeasuredHeight(), backgroundPaint);

        final int size = Math.max(14, Math.min(40, PengramConfig.getLyricsSize()));
        final boolean bold = PengramConfig.getBool(PengramConfig.KEY_LYRICS_BOLD, true);
        final boolean shadow = PengramConfig.getBool(PengramConfig.KEY_LYRICS_SHADOW, true);
        final int align = PengramConfig.getLyricsAlign();
        final float dimAlpha = Math.max(0.15f, PengramConfig.getLyricsDim() / 100f);

        textPaint.setTextSize(dp(size));
        textPaint.setTypeface(bold ? Typeface.create(Typeface.DEFAULT, Typeface.BOLD) : Typeface.DEFAULT);
        if (shadow) {
            textPaint.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        } else {
            textPaint.clearShadowLayer();
        }

        final String[] lines = new String[]{
                getString(R.string.PengramLyricsPreviewLine1),
                getString(R.string.PengramLyricsPreviewLine2),
                getString(R.string.PengramLyricsPreviewLine3)};
        // средняя строка — «играющая»: полный цвет и подпись; соседи приглушены
        final int activeColor = Theme.getColor(Theme.key_dialogTextBlack);
        float x = dp(18);
        textPaint.setTextAlign(Paint.Align.LEFT);
        if (align == PengramConfig.LYRICS_ALIGN_CENTER) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            x = width / 2f;
        } else if (align == PengramConfig.LYRICS_ALIGN_RIGHT) {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            x = width - dp(18);
        }

        final float step = lineHeight();
        float baseline = dp(14) + step * 0.75f;
        for (int i = 0; i < lines.length; i++) {
            if (i == 1) {
                textPaint.setColor(activeColor);
                textPaint.setAlpha(255);
            } else {
                textPaint.setColor(activeColor);
                textPaint.setAlpha(Math.round(255 * dimAlpha));
            }
            canvas.drawText(lines[i], x, baseline, textPaint);
            baseline += step;
        }
        textPaint.setAlpha(255);
    }
}
