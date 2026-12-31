package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PengramConfig;
import org.telegram.ui.ActionBar.Theme;

/**
 * Декоративное «жидкое стекло» для плоских плашек: полупрозрачный тон по
 * плотности стекла (пользовательский ползунок), световой кант и бегущий блик.
 * Плашка закрепа перекрывает собой список — размыть «за собой» физически
 * нечего, поэтому работает тонированная плёнка, а не захват экрана.
 * Включение — ключом chatPinnedGlass (по умолчанию выключен).
 */
public final class PengramGlassTintView extends View {

    /** Когда слой разрешён: свой ключ поверхности. */
    public interface Gate {
        boolean enabled();
    }

    private final PengramGlassSheen sheen = new PengramGlassSheen();
    private final Theme.ResourcesProvider resources;
    private final Gate gate;
    private final float radius;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final TLGen_Rect sheenBounds = new TLGen_Rect();
    private final Runnable skinUpdate = this::syncState;

    public PengramGlassTintView(Context context, Theme.ResourcesProvider resourcesProvider, float radiusDp, Gate gate) {
        super(context);
        resources = resourcesProvider;
        this.gate = gate;
        radius = AndroidUtilities.dp(radiusDp);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(AndroidUtilities.dp(1));
        setWillNotDraw(false);
        setClickable(false);
        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                PengramGlassSkin.register(skinUpdate);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                PengramGlassSkin.unregister(skinUpdate);
            }
        });
        if (isAttachedToWindow()) {
            PengramGlassSkin.register(skinUpdate);
        }
        syncState();
    }

    /** Состояние тумблера читается снаружи: вкладка/скрытие + перерисовка. */
    public void syncState() {
        final boolean enabled = gate.enabled();
        if (getVisibility() != (enabled ? VISIBLE : GONE)) {
            setVisibility(enabled ? VISIBLE : GONE);
        }
        if (enabled) {
            sheen.configure(PengramConfig.isGlassSheenEnabled(), resources);
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!gate.enabled()) return;

        // Плёнка — от фактического цвета плашки, а не чистый чёрный/белый:
        // раньше base был 0x000000/0xffffff с альфой до 90%, и на тёмной теме
        // плашка закрепа становилась глухой чёрной плитой. Теперь тон слегка
        // осветляет/затемняет саму поверхность, а плотность стекла лишь
        // наполовину превращается в альфу плёнки (20…90% -> ~10…46%).
        final int surface = Theme.getColor(Theme.key_windowBackgroundWhite, resources);
        final int luminance = ((surface >> 16) & 0xFF) * 299 + ((surface >> 8) & 0xFF) * 587 + (surface & 0xFF) * 114;
        final boolean lightBackground = luminance / 1000 > 140;
        final int opacity = Math.max(20, Math.min(90, PengramConfig.getGlassOpacity()));
        final int tintBase = lightBackground
                ? ColorUtils.blendARGB(surface, 0xFF000000, 0.10f)
                : ColorUtils.blendARGB(surface, 0xFFFFFFFF, 0.22f);
        final int alpha = Math.round(opacity / 100f * 255f * 0.5f);
        fillPaint.setColor(ColorUtils.setAlphaComponent(tintBase, Math.max(24, Math.min(118, alpha))));
        bounds.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(bounds, radius, radius, fillPaint);

        // световой кант: на светлой теме — тёмный, на тёмной — светлый
        strokePaint.setColor(lightBackground ? 0x22000000 : 0x59ffffff);
        final float inset = strokePaint.getStrokeWidth() / 2f;
        bounds.inset(inset, inset);
        canvas.drawRoundRect(bounds, radius, radius, strokePaint);
        bounds.inset(-inset, -inset);

        if (PengramConfig.isGlassSheenEnabled()) {
            sheenBounds.set(0, 0, getWidth(), getHeight());
            sheen.draw(canvas, this, sheenBounds);
        }
    }
}
