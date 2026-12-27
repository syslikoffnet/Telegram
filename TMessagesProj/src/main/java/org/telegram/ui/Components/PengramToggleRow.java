package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

/**
 * Строка-переключатель Pengram: название, необязательное пояснение и таблетка
 * с подписью «Вкл» / «Выкл». Состояние видно и по цвету, и по тексту — не нужно
 * угадывать, что значит голубой или серый кружок.
 *
 * <p>Вся строка — одна кнопка: тап в любом месте переключает значение.
 * Вызывающий код сам решает, что делать с новым значением (см. onClick в настройках).
 */
public class PengramToggleRow extends LinearLayout {

    private final PillSwitch pill;

    public PengramToggleRow(Context context, Theme.ResourcesProvider resourcesProvider,
                            CharSequence title, CharSequence subtitle, boolean checked) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(56));
        setPadding(dp(21), dp(10), dp(16), dp(10));
        setBackground(Theme.getSelectorDrawable(false));
        setClickable(true);

        final LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);

        final TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setText(title);
        texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (!TextUtils.isEmpty(subtitle)) {
            final TextView subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
            subtitleView.setMaxLines(2);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            subtitleView.setText(subtitle);
            texts.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        }
        addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        pill = new PillSwitch(context, resourcesProvider);
        pill.setChecked(checked, false);
        addView(pill, LayoutHelper.createLinear(dp(68), dp(34), Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
    }

    public void setChecked(boolean checked, boolean animated) {
        pill.setChecked(checked, animated);
    }

    public boolean isChecked() {
        return pill.checked;
    }

    /** таблетка: цветная дорожка, белый ползунок и подпись с текущим состоянием */
    private static class PillSwitch extends View {
        private final Theme.ResourcesProvider resourcesProvider;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean checked;
        // 0 — выключено, 1 — включено; плавно меняется при переключении
        private float progress;
        private ValueAnimator animator;

        PillSwitch(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.resourcesProvider = resourcesProvider;
            textPaint.setTextSize(dp(12));
            textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }

        void setChecked(boolean value, boolean animated) {
            checked = value;
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            final float target = value ? 1f : 0f;
            if (!animated) {
                progress = target;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(progress, target);
            animator.setDuration(240);
            animator.setInterpolator(new DecelerateInterpolator(1.6f));
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth();
            final float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            final int onColor = Theme.getColor(Theme.key_switchTrackChecked, resourcesProvider);
            final int offColor = Theme.getColor(Theme.key_switchTrack, resourcesProvider);
            final int thumbColor = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
            final int offText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);

            // дорожка плавно перекрашивается
            paint.setColor(blend(offColor, onColor, progress));
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, h / 2f, h / 2f, paint);

            // ползунок едет от левого края к правому
            final float inset = dp(3);
            final float d = h - inset * 2;
            final float left = inset;
            final float right = w - inset - d;
            final float cx = left + (right - left) * progress + d / 2f;
            paint.setColor(thumbColor);
            canvas.drawCircle(cx, h / 2f, d / 2f, paint);

            // подпись стоит в свободной половине: «Вкл» — слева, «Выкл» — справа
            final boolean on = progress >= 0.5f;
            final String label = LocaleController.getString(on ? R.string.PengramToggleOn : R.string.PengramToggleOff);
            textPaint.setColor(on ? thumbColor : offText);
            final float textX = on ? w * 0.32f : w * 0.68f;
            final float textY = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f;
            canvas.drawText(label, textX - textPaint.measureText(label) / 2f, textY, textPaint);
        }

        private static int blend(int from, int to, float t) {
            final int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
            final int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
            final int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
            final int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
            return Color.argb(a, r, g, b);
        }
    }
}
