package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.PengramAvatarPlacementView;
import org.telegram.ui.Components.PengramDialogPreviewView;
import org.telegram.ui.Components.PengramMessagePreviewView;

import java.util.ArrayList;

/**
 * Pengram: «Вид сообщений» — визуальная настройка вместо списка галочек.
 * Сверху живое превью настоящего чата, снизу — аватарку можно перетащить туда,
 * где она должна быть: слева, справа, до ника, после ника или вообще спрятать.
 */
public class PengramChatLookActivity extends BaseFragment {

    private final int highlightRes;
    public PengramChatLookActivity() { this(0); }
    public PengramChatLookActivity(int highlightRes) { this.highlightRes = highlightRes; }

    private PengramMessagePreviewView preview;
    private PengramAvatarPlacementView placement;
    private PengramDialogPreviewView dialogPreview;
    private final ArrayList<TextView> shapeChips = new ArrayList<>();

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getString(R.string.PengramChatLook));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        final ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        final LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, dp(24));
        scrollView.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        preview = new PengramMessagePreviewView(context, null);
        content.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView avatarHeader = header(context, getString(R.string.PengramAvatarPos));
        content.addView(avatarHeader);
        content.addView(hint(context, getString(R.string.PengramAvatarPlacementHint)));

        placement = new PengramAvatarPlacementView(context);
        placement.setCallback(position -> {
            if (preview != null) {
                preview.update();
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
        });
        content.addView(placement, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        // ---------- единая форма аватарок по всему приложению ----------
        final TextView dialogHeader = header(context, getString(R.string.PengramAvatarShape));
        content.addView(dialogHeader);
        content.addView(hint(context, getString(R.string.PengramAvatarShapeInfo)));

        dialogPreview = new PengramDialogPreviewView(context);
        content.addView(dialogPreview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        final LinearLayout shapeRow = new LinearLayout(context);
        shapeRow.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(shapeRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 8, 8, 0));
        shapeChips.clear();
        for (int a = 0; a < PengramConfig.DIALOG_AVATAR_COUNT; ++a) {
            final int shape = a;
            final TextView chip = new TextView(context);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            chip.setSingleLine(true);
            chip.setGravity(Gravity.CENTER);
            chip.setTypeface(AndroidUtilities.bold());
            chip.setText(getString(PengramConfig.getDialogAvatarShapeShortName(shape)));
            chip.setOnClickListener(v -> {
                PengramConfig.setDialogAvatarShape(shape);
                updateShapeChips(true);
                if (dialogPreview != null) {
                    dialogPreview.invalidate();
                }
                if (preview != null) {
                    preview.update();
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            });
            shapeChips.add(chip);
            shapeRow.addView(chip, LayoutHelper.createLinear(0, 42, 1f, 3, 0, 3, 0));
        }
        updateShapeChips(false);

        final TextView more = new TextView(context);
        more.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        more.setTypeface(AndroidUtilities.bold());
        more.setGravity(Gravity.CENTER);
        more.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        more.setText(getString(R.string.PengramChatLookMore));
        more.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12),
                Theme.getColor(Theme.key_featuredStickers_addButton),
                Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
        more.setOnClickListener(v -> presentFragment(PengramSettingsActivity.fragmentForSection(PengramSettingsActivity.SECTION_CHAT_MESSAGES)));
        content.addView(more, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 12, 18, 12, 0));

        if (highlightRes == R.string.PengramAvatarPos || highlightRes == R.string.PengramDialogAvatars || highlightRes == R.string.PengramAvatarShape) {
            final TextView target = highlightRes == R.string.PengramAvatarPos ? avatarHeader : dialogHeader;
            scrollView.post(() -> {
                scrollView.smoothScrollTo(0, Math.max(0, target.getTop() - dp(72)));
                target.setBackgroundColor(Theme.getColor(Theme.key_listSelector));
                target.postDelayed(() -> target.setBackgroundColor(android.graphics.Color.TRANSPARENT), 2200);
            });
        }
        fragmentView = scrollView;
        return fragmentView;
    }

    private void updateShapeChips(boolean animated) {
        final int selected = PengramConfig.getDialogAvatarShape();
        for (int a = 0; a < shapeChips.size(); ++a) {
            final TextView chip = shapeChips.get(a);
            final boolean active = a == selected;
            chip.setTextColor(active
                    ? Theme.getColor(Theme.key_featuredStickers_buttonText)
                    : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            chip.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12),
                    active ? Theme.getColor(Theme.key_featuredStickers_addButton) : Theme.getColor(Theme.key_windowBackgroundWhite),
                    Theme.getColor(Theme.key_listSelector)));
            if (animated && active) {
                chip.animate().cancel();
                chip.setScaleX(0.94f);
                chip.setScaleY(0.94f);
                chip.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
            }
        }
    }

    private TextView header(Context context, CharSequence text) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        view.setTypeface(AndroidUtilities.bold());
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader));
        view.setText(text);
        view.setPadding(dp(20), dp(16), dp(20), dp(2));
        return view;
    }

    private TextView hint(Context context, CharSequence text) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        view.setText(text);
        view.setPadding(dp(20), dp(2), dp(20), dp(6));
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (preview != null) {
            preview.update();
        }
        if (placement != null) {
            placement.update();
        }
        if (dialogPreview != null) {
            dialogPreview.invalidate();
        }
        updateShapeChips(false);
    }

    @Override
    public boolean needDelayOpenAnimation() {
        return true;
    }
}
