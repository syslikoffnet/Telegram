package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;

/**
 * Выбор из нескольких коротких вариантов прямо в строке настроек.
 *
 * <p>Вместо отдельного окна со списком (лишний тап и лишний экран) все варианты
 * видны сразу: активный сегмент подсвечен цветом переключателя, остальные
 * приглушены. Подходит для 2–4 вариантов; длинные списки остаются в шторке.
 */
public class PengramSegmentedRow extends LinearLayout {

    /** вызывается после выбора; индекс — позиция сегмента */
    public interface OnChange {
        void onChanged(int index);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextView[] segments;
    private final OnChange onChange;
    private int selected;

    public PengramSegmentedRow(Context context, Theme.ResourcesProvider resourcesProvider,
                               CharSequence title, CharSequence[] options, int selected, OnChange onChange) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.onChange = onChange;
        this.selected = Math.max(0, Math.min(options.length - 1, selected));
        setOrientation(VERTICAL);
        setPadding(dp(21), dp(10), dp(21), dp(12));

        final TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setText(title);
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final LinearLayout track = new LinearLayout(context);
        track.setOrientation(HORIZONTAL);
        track.setPadding(dp(3), dp(3), dp(3), dp(3));
        track.setBackground(roundRect(Theme.getColor(Theme.key_switchTrack, resourcesProvider), dp(11)));

        segments = new TextView[options.length];
        for (int a = 0; a < options.length; ++a) {
            final int index = a;
            final TextView segment = new TextView(context);
            segment.setGravity(Gravity.CENTER);
            segment.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            segment.setSingleLine(true);
            segment.setEllipsize(TextUtils.TruncateAt.END);
            segment.setText(options[a]);
            segment.setOnClickListener(v -> select(index));
            segments[a] = segment;
            track.addView(segment, LayoutHelper.createLinear(0, 32, 1f));
        }
        addView(track, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        refresh();
    }

    private void select(int index) {
        if (index == selected) {
            return;
        }
        selected = index;
        refresh();
        // лёгкая пульсация выбранного сегмента — видно, что нажатие принято
        segments[index].animate().scaleX(0.94f).scaleY(0.94f).setDuration(70).withEndAction(() ->
                segments[index].animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
        if (onChange != null) {
            onChange.onChanged(index);
        }
    }

    private void refresh() {
        final int active = Theme.getColor(Theme.key_switchTrackChecked, resourcesProvider);
        final int activeText = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        final int idle = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        for (int a = 0; a < segments.length; ++a) {
            final boolean on = a == selected;
            segments[a].setTextColor(on ? activeText : idle);
            segments[a].setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            segments[a].setBackground(on ? roundRect(active, dp(8)) : null);
        }
    }

    private static GradientDrawable roundRect(int color, int radius) {
        final GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }
}
