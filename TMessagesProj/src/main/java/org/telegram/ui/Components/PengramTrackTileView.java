package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.PengramMusicMeta;
import org.telegram.ui.ActionBar.Theme;

/**
 * Pengram: плитка единого списка треков для дизайнов «Сетка» (3 колонки) и
 * «Карточки» (2 колонки): обложка на всю ширину ячейки, название и
 * исполнитель под ней. Размеры текста и скругление берутся из стиля той же
 * поверхности, что и у рядов ({@link PengramTrackListRow}).
 */
public class PengramTrackTileView extends LinearLayout {

    private final BackupImageView cover;
    private final TextView title;
    private final TextView artist;
    private final boolean big;
    private final int surface;

    private int accentColor = 0xFF5FD0A0;
    private boolean active;

    private final PengramConfig.ChangeListener configListener;

    public PengramTrackTileView(Context context, int surface, boolean big) {
        super(context);
        this.surface = surface;
        this.big = big;
        configListener = key -> {
            if (key != null && key.startsWith(PengramConfig.trackListKey(surface, ""))) {
                applyStyle();
            }
        };
        setOrientation(VERTICAL);
        setPadding(dp(6), dp(6), dp(6), dp(8));

        cover = new BackupImageView(context);
        addView(cover, new LayoutParams(LayoutParams.MATCH_PARENT, dp(big ? 128 : 84)));

        title = new TextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, big ? 14 : 12);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setTextColor(0xFFFFFFFF);
        addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        artist = new TextView(context);
        artist.setTextSize(TypedValue.COMPLEX_UNIT_DIP, big ? 12 : 10);
        artist.setTextColor(0x99FFFFFF);
        artist.setMaxLines(1);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        addView(artist, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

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

    public void setAccentColor(int accentColor) {
        if (this.accentColor != accentColor) {
            this.accentColor = accentColor;
            applyStyle();
        }
    }

    private void applyStyle() {
        final PengramConfig.TrackListStyle style = PengramConfig.trackListStyle(surface);
        cover.setRoundRadius(dp(style.coverRadiusDp));
        final int titleSize = Math.max(11, Math.min(16, style.titleSizeSp - 2));
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, titleSize);
        title.setTextColor(active ? accentColor : 0xFFFFFFFF);
        title.setTypeface(active ? AndroidUtilities.bold() : Typeface.DEFAULT);
        artist.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(9, titleSize - 2));
        artist.setVisibility(style.subtitle ? VISIBLE : GONE);
        setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14),
                active ? ColorUtils.setAlphaComponent(accentColor, 38) : 0x10FFFFFF, 0x22FFFFFF));
    }

    public void setTrack(MessageObject messageObject) {
        final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        active = playing != null && playing.getId() == messageObject.getId()
                && playing.getDialogId() == messageObject.getDialogId();
        final String[] pair = PengramConfig.isSmartTrackRecognition()
                ? PengramMusicMeta.resolveDisplayPair(messageObject)
                : new String[]{messageObject.getMusicAuthor(false), messageObject.getMusicTitle(false)};
        title.setText(pair[1]);
        artist.setText(pair[0]);
        applyStyle();
        PengramTrackListRow.loadCover(cover, messageObject, pair, big ? 200 : 120,
                PengramConfig.trackListStyle(surface).coverRadiusDp);
    }

    /** та же плитка с образцовой начинкой — для живого превью в настройках */
    public void setPreview(String titleText, String artistText, Bitmap coverBitmap, boolean isActive) {
        active = isActive;
        title.setText(titleText);
        artist.setText(artistText);
        applyStyle();
        cover.setTag(null);
        if (coverBitmap != null) {
            cover.setImageDrawable(new BitmapDrawable(getResources(), coverBitmap));
        } else {
            cover.setImageDrawable(PengramTrackListRow.makeCoverPlaceholder(
                    titleText + "\n" + artistText,
                    PengramConfig.trackListStyle(surface).coverRadiusDp));
        }
    }
}
