package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import org.telegram.messenger.PengramConfig;

/**
 * Pengram: живое превью единого списка треков в настройках. Содержимое —
 * настоящие компоненты списка ({@link PengramTrackListRow} или
 * {@link PengramTrackTileView}) в выбранном дизайне поверхности: при смене
 * варианта или размеров превью перестраивается сразу по подписке на конфиг.
 */
public class PengramTrackListPreviewView extends LinearLayout {

    private final int surface;
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int shaderHeight = -1;
    private static Bitmap sampleCoverA;
    private static Bitmap sampleCoverB;

    private final PengramConfig.ChangeListener configListener;

    public PengramTrackListPreviewView(Context context, int surface) {
        super(context);
        this.surface = surface;
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setPadding(dp(4), dp(6), dp(4), dp(6));
        configListener = key -> {
            if (key != null && key.startsWith(PengramConfig.trackListKey(surface, ""))) {
                rebuild();
            }
        };
        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                PengramConfig.addChangeListener(configListener);
                rebuild();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                PengramConfig.removeChangeListener(configListener);
            }
        });
        rebuild();
    }

    private void rebuild() {
        removeAllViews();
        if (sampleCoverA == null) {
            sampleCoverA = sampleCover(0xFF7C5CFF, 0xFFFF8A3D);
            sampleCoverB = sampleCover(0xFF1FB6A6, 0xFF2D7DFF);
        }
        final int variant = PengramConfig.trackListStyle(surface).variant;
        if (variant == PengramConfig.TRACK_LIST_GRID || variant == PengramConfig.TRACK_LIST_CARDS) {
            final boolean big = variant == PengramConfig.TRACK_LIST_CARDS;
            final LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(HORIZONTAL);
            final int count = big ? 2 : 3;
            final String[][] samples = {
                    {"Midnight City", "Neon Skyline"},
                    {"Solar Wind", "Aurora Fields"},
                    {"Paper Planes", "The Wanderers"},
            };
            final Bitmap[] covers = {sampleCoverA, sampleCoverB, null};
            for (int i = 0; i < count; i++) {
                final PengramTrackTileView tile = new PengramTrackTileView(getContext(), surface, big);
                tile.setPreview(samples[i][0], samples[i][1], covers[i], i == 0);
                row.addView(tile, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
            }
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            return;
        }
        final PengramTrackListRow row0 = new PengramTrackListRow(getContext(), surface);
        row0.setPreview("Midnight City", "Neon Skyline", "3:42", sampleCoverA, true, true);
        final PengramTrackListRow row1 = new PengramTrackListRow(getContext(), surface);
        row1.setPreview("Solar Wind", "Aurora Fields", "4:05", sampleCoverB, false, true);
        final PengramTrackListRow row2 = new PengramTrackListRow(getContext(), surface);
        row2.setPreview("Paper Planes", "The Wanderers", "2:58", null, false, false);
        addView(row0, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addView(row1, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addView(row2, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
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
