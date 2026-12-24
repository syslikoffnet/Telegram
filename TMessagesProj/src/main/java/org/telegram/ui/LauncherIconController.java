package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
        // Проверка — IPC в PackageManager: на холодном старте главного потока
        // это заметные миллисекунды блокировки. Ремонт иконки никуда не
        // торопится — делаем его в фоне.
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            for (LauncherIcon icon : LauncherIcon.values()) {
                if (isEnabled(icon)) {
                    return;
                }
            }
            setIcon(LauncherIcon.DEFAULT);
        });
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        int i = ctx.getPackageManager().getComponentEnabledSetting(icon.getComponentName(ctx));
        return i == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || i == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    public static void setIcon(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        for (LauncherIcon i : LauncherIcon.values()) {
            pm.setComponentEnabledSetting(i.getComponentName(ctx), i == icon ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED :
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public enum LauncherIcon {
        DEFAULT("DefaultIcon", R.drawable.icon_background_sa, R.mipmap.icon_foreground_sa, R.string.AppIconDefault),
        PENGRAM("PengramIcon", R.drawable.pengram_icon_1_background, R.drawable.pengram_penguin_dark, R.string.AppIconPengram),
        PENGRAM_NIGHT("PengramNightIcon", R.drawable.pengram_icon_2_background, R.drawable.pengram_penguin_light, R.string.AppIconPengramNight),
        PENGRAM_ICE("PengramIceIcon", R.drawable.pengram_icon_3_background, R.drawable.pengram_penguin_dark, R.string.AppIconPengramIce),
        PENGRAM_SUNSET("PengramSunsetIcon", R.drawable.pengram_icon_4_background, R.drawable.pengram_penguin_light, R.string.AppIconPengramSunset),
        PENGRAM_NEON("PengramNeonIcon", R.drawable.pengram_icon_5_background, R.drawable.pengram_penguin_light, R.string.AppIconPengramNeon),
        PENGRAM_GOLD("PengramGoldIcon", R.drawable.pengram_icon_6_background, R.drawable.pengram_penguin_gold, R.string.AppIconPengramGold),
        VINTAGE("VintageIcon", R.drawable.icon_6_background_sa, R.mipmap.icon_6_foreground_sa, R.string.AppIconVintage),
        AQUA("AquaIcon", R.drawable.icon_4_background_sa, R.mipmap.icon_4_foreground_sa, R.string.AppIconAqua),
        PREMIUM("PremiumIcon", R.drawable.icon_3_background_sa, R.mipmap.icon_3_foreground_sa, R.string.AppIconPremium, true),
        TURBO("TurboIcon", R.drawable.icon_5_background_sa, R.mipmap.icon_5_foreground_sa, R.string.AppIconTurbo, true),
        NOX("NoxIcon", R.mipmap.icon_2_background_sa, R.mipmap.icon_2_foreground_sa, R.string.AppIconNox, true);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}
