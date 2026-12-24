package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

/**
 * Pengram: «уголок» аккаунтов для шпиона (истории).
 *
 * Вместо строки-пикера с диалогом — ряд аватар-«уголков» сверху раздела:
 * слева «все аккаунты», дальше по одному на каждый активный аккаунт.
 * Одно касание выбирает, кольцо вокруг аватарки показывает текущий выбор,
 * подписи — имена. При нехватке ширины ряд прокручивается вбок.
 */
public class PengramSpyAccountStripView extends HorizontalScrollView {

    public interface OnAccountSelected {
        void onAccountSelected(int account);
    }

    private static final int AVATAR_DP = 56;
    private static final int TILE_WIDTH_DP = 80;

    private final Theme.ResourcesProvider resourcesProvider;
    private final LinearLayout row;
    private OnAccountSelected listener;
    private int selected = -1;

    public PengramSpyAccountStripView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setHorizontalScrollBarEnabled(false);
        setFillViewport(true);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.CENTER_HORIZONTAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(8));
        addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
    }

    public void setOnAccountSelected(OnAccountSelected listener) {
        this.listener = listener;
    }

    /** Перестроить уголок под текущий выбор; имена и фото берутся свежими */
    public void setSelected(int account) {
        selected = account;
        row.removeAllViews();
        final ArrayList<Integer> accounts = new ArrayList<>();
        accounts.add(-1);
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                accounts.add(a);
            }
        }
        for (int a : accounts) {
            row.addView(createTile(a), LayoutHelper.createLinear(TILE_WIDTH_DP, LayoutHelper.WRAP_CONTENT, 0, 0, 2, 0, 0));
        }
        // выбранное — в кадр, если ряд не влез целиком
        post(() -> {
            for (int i = 0; i < row.getChildCount(); i++) {
                if (row.getChildAt(i).getTag() instanceof Integer && (Integer) row.getChildAt(i).getTag() == selected && row.getChildCount() > 1) {
                    scrollTo(Math.max(0, row.getChildAt(i).getLeft() - dp(24)), 0);
                    break;
                }
            }
        });
    }

    private View createTile(final int account) {
        final boolean isSelected = account == selected;
        final LinearLayout tile = new LinearLayout(getContext());
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setTag(account);
        tile.setContentDescription(accountName(account));

        final FrameLayout ring = new FrameLayout(getContext());
        final int ringInset = dp(3);
        final int radius = PengramConfig.dialogAvatarRadius(dp(AVATAR_DP / 2));
        if (isSelected) {
            final GradientDrawable stroke = new GradientDrawable();
            stroke.setShape(GradientDrawable.RECTANGLE);
            stroke.setCornerRadius(radius + ringInset);
            stroke.setStroke(dp(2), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
            stroke.setColor(0x00000000);
            ring.setBackground(stroke);
        }
        ring.setPadding(ringInset, ringInset, ringInset, ringInset);

        // LayoutHelper принимает dp; отступ кольца — 3dp с каждой стороны
        final int inner = AVATAR_DP - 6;
        if (account < 0) {
            final ImageView icon = new ImageView(getContext());
            icon.setImageResource(R.drawable.msg_contacts);
            icon.setColorFilter(Theme.getColor(isSelected
                    ? Theme.key_featuredStickers_addButton
                    : Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
            final FrameLayout circle = new FrameLayout(getContext());
            circle.setBackground(Theme.createRoundRectDrawable(
                    PengramConfig.dialogAvatarRadius(dp(AVATAR_DP / 2) - ringInset),
                    Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider)));
            circle.addView(icon, LayoutHelper.createFrame(dp(26), dp(26), Gravity.CENTER));
            ring.addView(circle, LayoutHelper.createFrame(inner, inner, Gravity.CENTER));
        } else {
            final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
            final AvatarDrawable drawable = new AvatarDrawable();
            drawable.setInfo(account, user);
            final BackupImageView avatar = new BackupImageView(getContext());
            avatar.setImageDrawable(drawable);
            avatar.setRoundRadius(Math.max(dp(2), radius - ringInset));
            ring.addView(avatar, LayoutHelper.createFrame(inner, inner, Gravity.CENTER));
        }
        tile.addView(ring, LayoutHelper.createLinear(AVATAR_DP, AVATAR_DP));

        final TextView name = new TextView(getContext());
        name.setText(accountName(account));
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setTextColor(Theme.getColor(isSelected
                ? Theme.key_windowBackgroundWhiteBlackText
                : Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
        if (isSelected) {
            name.setTypeface(AndroidUtilities.bold());
        }
        tile.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0, 0));

        tile.setOnClickListener(v -> {
            if (listener != null && account != selected) {
                listener.onAccountSelected(account);
            }
        });
        return tile;
    }

    private String accountName(int account) {
        if (account < 0) {
            return getString(R.string.PengramSpyAllAccounts);
        }
        final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        if (user == null) {
            return getString(R.string.PengramSpyAccountNumber) + " " + (account + 1);
        }
        final String name = UserObject.getUserName(user);
        return TextUtils.isEmpty(name) ? getString(R.string.PengramSpyAccountNumber) + " " + (account + 1) : name;
    }
}
