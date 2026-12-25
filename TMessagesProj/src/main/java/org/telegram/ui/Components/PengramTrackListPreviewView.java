package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;


/**
 * Pengram: живое превью единого списка треков в настройках. Три настоящих
 * {@link PengramTrackListRow} с образцовой начинкой на фоне, похожем на фон
 * самих окон списка: высота превью следует за высотой строки, а сами ряды
 * подписаны на конфиг и перестраиваются в момент изменения настроек.
 */
public class PengramTrackListPreviewView extends LinearLayout {

    private final PengramTrackListRow[] rows = new PengramTrackListRow[3];
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int shaderHeight = -1;

    public PengramTrackListPreviewView(Context context, int surface) {
        super(context);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setPadding(dp(4), dp(6), dp(4), dp(6));

        final Bitmap coverA = sampleCover(0xFF7C5CFF, 0xFFFF8A3D);
        final Bitmap coverB = sampleCover(0xFF1FB6A6, 0xFF2D7DFF);
        rows[0] = new PengramTrackListRow(context, surface);
        rows[0].setPreview("Midnight City", "Neon Skyline", "3:42", coverA, true, true);
        rows[1] = new PengramTrackListRow(context, surface);
        rows[1].setPreview("Solar Wind", "Aurora Fields", "4:05", coverB, false, true);
        rows[2] = new PengramTrackListRow(context, surface);
        rows[2].setPreview("Paper Planes", "The Wanderers", "2:58", null, false, false);
        for (PengramTrackListRow row : rows) {
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        setBackground(null);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final int height = getHeight();
        if (height > 0) {
            if (shaderHeight != height) {
                shaderHeight = height;
                // Тот же глубокий градиент, что у окон списка/плеера.
                backgroundPaint.setShader(new LinearGradient(0, 0, 0, height,
                        new int[]{0xFF1B2129, 0xFF0E1115}, null, Shader.TileMode.CLAMP));
            }
            canvas.drawRect(0, 0, getWidth(), height, backgroundPaint);
        }
    }

    private static Bitmap sampleCover(int from, int to) {
        final Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 96, 96, from, to, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 96, 96, paint);
        paint.setShader(null);
        paint.setColor(0x66FFFFFF);
        canvas.drawCircle(28, 30, 13, paint);
        canvas.drawCircle(68, 60, 19, paint);
        paint.setColor(0x33FFFFFF);
        canvas.drawCircle(68, 60, 26, paint);
        return bitmap;
    }

}
