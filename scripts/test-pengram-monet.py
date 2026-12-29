#!/usr/bin/env python3
"""Task 8: Monet themes, wallpaper refresh, name-color harmonization."""
import colorsys
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
failures = []


def check(cond, label):
    if cond:
        print("OK  ", label)
    else:
        failures.append(label)
        print("FAIL", label)


def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


monet = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramMonet.java")
theme = read("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/Theme.java")
launch = read("TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java")
mc = read("TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java")
settings = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSettingsActivity.java") + read("TMessagesProj/src/main/java/org/telegram/ui/PengramAppearanceActivity.java")

# --- PengramMonet: wallpaper listener + generation + harmonize ---
for token in [
    "registerWallpaperListener(Context context)",
    "addOnColorsChangedListener",
    "AndroidUtilities.runOnUIThread(() -> update(ApplicationLoader.applicationContext), 80)",
    "public static int paletteGeneration()",
    "public static int lastAccentColor()",
    "paletteGeneration++",
    "harmonizeNameColor(int color)",
    "hsl[1] < 0.08f",
    "isSupported()",
    "Build.VERSION_CODES.S",
]:
    check(token in monet, f"PengramMonet: {token}")

check("registerWallpaperListener(this)" in launch, "LaunchActivity registers listener")

# --- Theme registration ---
for token in [
    'themeInfo.name = "Monet Light"',
    'themeInfo.assetName = "monet_light.attheme"',
    'themeInfo.name = "Monet Dark"',
    'themeInfo.assetName = "monet_dark.attheme"',
    'themeInfo.name = "Monet Black"',
    'themeInfo.assetName = "monet_black.attheme"',
    'themesDict.put("Monet Light", themeInfo)',
    'themesDict.put("Monet Dark", themeInfo)',
    'themesDict.put("Monet Black", themeInfo)',
    '"Monet Dark".equals(name)',
    '"Monet Black".equals(name)',
    '"Monet Light".equals(name)',
    "themeInfo.sortIndex = 6",
    "themeInfo.sortIndex = 7",
    "themeInfo.sortIndex = 8",
]:
    check(token in theme, f"Theme: {token}")

# --- assets ---
def parse_attheme(name):
    values = {}
    for ln in (ROOT / f"TMessagesProj/src/main/assets/{name}").read_text(encoding="utf-8").splitlines():
        m = re.match(r"^([A-Za-z_][A-Za-z0-9_]*)=(-?\d+)$", ln.strip())
        if m:
            values[m.group(1)] = int(m.group(2)) & 0xFFFFFFFF
    return values


for name in ["monet_light.attheme", "monet_dark.attheme", "monet_black.attheme"]:
    check((ROOT / f"TMessagesProj/src/main/assets/{name}").exists(), f"asset {name} exists")

black = parse_attheme("monet_black.attheme")
check(black.get("windowBackgroundWhite") == 0xFF000000, "monet_black windowBackgroundWhite is pure black")
check(black.get("actionBarDefault") == 0xFF000000, "monet_black actionBarDefault is pure black")
check(black.get("windowBackgroundGray") == 0xFF000000, "monet_black windowBackgroundGray is pure black")

dark = parse_attheme("monet_dark.attheme")
check(dark.get("windowBackgroundWhite") == 0xFF1D2126, "monet_dark neutral surface")
check(dark.get("windowBackgroundWhite") != black.get("windowBackgroundWhite"), "dark and black themes differ")

light = parse_attheme("monet_light.attheme")
check(light.get("windowBackgroundWhite") == 0xFFF7F9FC, "monet_light tinted white surface")

# --- name color harmonization wiring ---
for token in [
    "PengramMonet.isEnabled()) {",
    "PengramMonet.paletteGeneration()",
    "harmonizedColors.clear()",
    "raw.harmonizedCopy()",
    "public PeerColor harmonizedCopy()",
    "copy.colors[i] = PengramMonet.harmonizeNameColor(colors[i])",
    "copy.darkColors[i] = PengramMonet.harmonizeNameColor(darkColors[i])",
]:
    check(token in mc, f"MessagesController: {token}")

# stock behavior when disabled: raw colors returned
check("return colorsById.get(colorId);" in mc, "raw colors when Monet off")

# --- settings gating below Android 12 ---
check("PengramMonet.isSupported()" in settings, "settings rows gated by isSupported")
check(settings.count("PengramMonet.isSupported()") >= 1, "monet settings hidden below API 31")
check("PengramMonet.update(getContext())" in settings, "toggle refreshes monet immediately")

# --- harmonize math simulation (mirrors Java) ---
def harmonize(color, accent):
    def to_hsl(c):
        r, g, b = ((c >> 16) & 255) / 255, ((c >> 8) & 255) / 255, (c & 255) / 255
        h, l, s = colorsys.rgb_to_hls(r, g, b)
        return h * 360, s, l
    h, s, l = to_hsl(color)
    if s < 0.08:
        return color
    ah, asal, _ = to_hsl(accent)
    dh = ah - h
    if dh > 180:
        dh -= 360
    elif dh < -180:
        dh += 360
    h = (h + dh * 0.35) % 360
    s = s + (asal - s) * 0.2
    r, g, b = colorsys.hls_to_rgb(h / 360, l, s)
    return (0xFF << 24) | (round(r * 255) << 16) | (round(g * 255) << 8) | round(b * 255)

def hue_of(c):
    r, g, b = ((c >> 16) & 255) / 255, ((c >> 8) & 255) / 255, (c & 255) / 255
    return colorsys.rgb_to_hls(r, g, b)[0] * 360

red, blue_accent = 0xFFE53935, 0xFF3E6BE0
out = harmonize(red, blue_accent)
def ang(a, b):
    d = abs(a - b) % 360
    return min(d, 360 - d)
check(ang(hue_of(out), hue_of(blue_accent)) < ang(hue_of(red), hue_of(blue_accent)), "sim: hue moves toward accent")
gray = 0xFF808080
check(harmonize(gray, blue_accent) == gray, "sim: gray untouched")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("ALL OK")
