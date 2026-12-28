package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;
import android.content.Context;
import android.os.Bundle;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.PengramAntiCrash;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.PengramLyrics;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.PengramHistory;
import org.telegram.messenger.PengramTextStyle;
import org.telegram.messenger.PengramVoiceChanger;
import org.telegram.messenger.PengramVoiceSelfPreview;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextCheckCell2;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.SwipeGestureSettingsView;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Cells.TextDetailCell;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.PengramMessageIslandView;
import org.telegram.ui.Components.PengramPenguinView;
import androidx.recyclerview.widget.LinearLayoutManager;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import java.util.ArrayList;

/**
 * Экраны Pengram про текст и ссылки: платформы ссылок, помощник ссылок,
 * инструменты ввода, цитаты-картинки и эффекты печати.
 */
public class PengramTextActivity extends PengramSectionActivity {

    public PengramTextActivity(int section) {
        super(section);
    }

    public PengramTextActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramTextActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_LINK_PLATFORMS: fillLinkPlatforms(items); break;
            default: break;
        }
    }

    @Override
    protected boolean onSectionSwitch(UItem item) {
        return false;
    }

    private void fillLinkPlatforms(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.PengramLinkHeaderPlatforms)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_YOUTUBE, true,
                getString(R.string.PengramLinkPlatformYoutubeRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_TIKTOK, true,
                getString(R.string.PengramLinkPlatformTiktokRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_INSTAGRAM, true,
                getString(R.string.PengramLinkPlatformInstagramRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_TWITTER, true,
                getString(R.string.PengramLinkPlatformTwitterRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_PINTEREST, true,
                getString(R.string.PengramLinkPlatformPinterestRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_VK, true,
                getString(R.string.PengramLinkPlatformVkRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_RUTUBE, true,
                getString(R.string.PengramLinkPlatformRutubeRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_REDDIT, true,
                getString(R.string.PengramLinkPlatformRedditRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_SOUNDCLOUD, true,
                getString(R.string.PengramLinkPlatformSoundcloudRow)));
        items.add(check(PengramConfig.KEY_LINK_PLAT_YANDEX, true,
                getString(R.string.PengramLinkPlatformYandexRow)));
        items.add(UItem.asShadow(getString(R.string.PengramLinkPlatformsInfo)));
    }
}