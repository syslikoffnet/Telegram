#!/usr/bin/env python3
"""Task 6.4: round-video zoom slider, lens presets, min-zoom (ultra-wide) range."""
import pathlib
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


session = read("TMessagesProj/src/main/java/org/telegram/utils/recorder/round/RoundVideoSession.java")
ctrl = read("TMessagesProj/src/main/java/org/telegram/utils/recorder/round/RoundVideoCameraController.java")
shared = read("TMessagesProj/src/main/java/org/telegram/utils/settings/SharedSettings.java")
view = read("TMessagesProj/src/main/java/org/telegram/ui/Components/InstantCameraView2.java")
act = read("TMessagesProj/src/main/java/org/telegram/ui/RoundVideoSettingsActivity.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")

# --- session: capabilities carry min ratio + lens presets, anchored mapping ---
for token in [
    "public static final class LensPreset",
    "public float getMinimumZoomRatio()",
    "public @NonNull List<LensPreset> getZoomLenses()",
    "public float zoomRatioForProgress(float progress)",
    "public float progressForZoomRatio(float ratio)",
    "public static float zoomRatioForProgress(float minimumRatio, float maximumRatio, float progress)",
    "public static float progressForZoomRatio(float minimumRatio, float maximumRatio, float ratio)",
    "minimumZoomRatio = info.minimumZoomRatio;",
    "zoomLenses = info.zoomLenses;",
    "cameraController.resetZoom();",
]:
    check(token in session, f"RoundVideoSession: {token}")
check("cameraController.setZoom(0f)" not in session, "session: no legacy setZoom(0) reset (0 now means min ratio)")

# --- controller: min ratio, physical lenses, anchored apply/dual/reset ---
for token in [
    "readMinimumZoomRatio",
    "readLensPresets",
    "basePhysicalCameraId",
    "sensorAreaOfPhysical",
    "getPhysicalCameraIds()",
    "LENS_INFO_AVAILABLE_FOCAL_LENGTHS",
    "new RoundVideoSession.LensPreset(1f, baseFocalLength)",
    "void resetZoom()",
    "zoomProgress = oneZoomProgress();",
    "Math.abs(currentZoomRatio() - 1f) > 0.001f",
    "float ratio = dualActiveMode ? 1f : currentZoomRatio();",
    "minimumZoomRatio = selection.minimumZoomRatio;",
    "zoomLenses = selection.zoomLenses;",
]:
    check(token in ctrl, f"RoundVideoCameraController: {token}")
check("1f + zoomProgress * (maximumZoomRatio - 1f)" not in ctrl, "controller: legacy 1x-anchored formula gone")
check("LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID" not in ctrl, "controller: active-id is CaptureResult metadata, not a characteristics key")
check("zoomProgress = 0f;" not in ctrl.split("switchCameraIfNeeded")[1].split("}")[0]
      if "switchCameraIfNeeded" in ctrl else False, "controller: switch does not zero zoomProgress")

# crop fallback cannot zoom out (min < 1 only where CONTROL_ZOOM_RATIO exists)
check("if (ratio < 1f) ratio = 1f;" in ctrl, "controller: crop fallback clamps ratio >= 1")

# --- settings ---
for token in [
    'BooleanSetting.of("round_video_zoom_slider", true)',
    'BooleanSetting.of("round_video_lenses", true)',
]:
    check(token in shared, f"SharedSettings: {token}")

for token in [
    "ROW_ZOOM_HEADER = 11",
    "ROW_ZOOM_SLIDER = 12",
    "ROW_LENSES = 13",
    "ROW_ZOOM_INFO = 14",
    "ROW_COUNT = BuildConfig.DEBUG_PRIVATE_VERSION ? 18 : 15",
    "SharedSettings.roundVideoZoomSlider.set(!SharedSettings.roundVideoZoomSlider.get())",
    "SharedSettings.roundVideoLenses.set(!SharedSettings.roundVideoLenses.get())",
    "R.string.RoundVideoZoomHeader",
    "R.string.RoundVideoZoomSlider",
    "R.string.RoundVideoLenses",
    "R.string.RoundVideoZoomInfo",
]:
    check(token in act, f"RoundVideoSettingsActivity: {token}")

for name in ["RoundVideoZoomHeader", "RoundVideoZoomSlider", "RoundVideoLenses", "RoundVideoZoomInfo"]:
    check(f'name="{name}"' in en, f"EN string {name}")
    check(f'name="{name}"' in ru, f"RU string {name}")

# --- view: slider, lens chips, anchored pinch ---
for token in [
    "private final class ZoomSliderView extends View",
    "rebuildLensChips()",
    "applyZoomPreset(float ratio)",
    "animateZoomToProgress(float targetProgress, long durationMs)",
    "pinchBaselineProgress = zoomProgress;",
    "pinchStartRatio",
    "animateZoomToProgress(pinchBaselineProgress, 350L)",
    "SharedSettings.roundVideoZoomSlider.get()",
    "SharedSettings.roundVideoLenses.get()",
    "formatZoomRatio",
    "updateZoomControls()",
    "zoomBaselineProgress = cameraCapabilities.progressForZoomRatio(1f);",
]:
    check(token in view, f"InstantCameraView2: {token}")
check("zoomProgress = 0f;" not in view.split("pinchZoomActive = pinchStartDistance > 0f;")[1].split("return true;")[0]
      if "pinchZoomActive = pinchStartDistance > 0f;" in view else False,
      "view: pinch start keeps baseline instead of zeroing progress")
check("animateZoomReset" not in view, "view: legacy reset-to-zero animator gone")

# --- simulations mirroring the Java math ---

def ratio_for_progress(mn, mx, p):
    p = max(0.0, min(1.0, p))
    return mn if mx <= mn else mn + p * (mx - mn)


def progress_for_ratio(mn, mx, r):
    if mx <= mn:
        return 0.0
    r = max(mn, min(mx, r))
    return (r - mn) / (mx - mn)


# ultra-wide capable camera: 0.5x..4x, 1x anchor inside the range
check(abs(progress_for_ratio(0.5, 4.0, 1.0) - 0.5 / 3.5) < 1e-9, "sim: 1x anchor for 0.5..4")
check(abs(ratio_for_progress(0.5, 4.0, progress_for_ratio(0.5, 4.0, 1.0)) - 1.0) < 1e-9, "sim: anchor roundtrip")
check(ratio_for_progress(0.5, 4.0, 0.0) == 0.5 and ratio_for_progress(0.5, 4.0, 1.0) == 4.0, "sim: endpoints")
check(progress_for_ratio(0.5, 4.0, 99.0) == 1.0 and progress_for_ratio(0.5, 4.0, 0.01) == 0.0, "sim: ratio clamped")

# legacy camera without ultra-wide: min == 1 keeps old behaviour (0 = 1x)
check(progress_for_ratio(1.0, 4.0, 1.0) == 0.0, "sim: no ultra-wide -> anchor at 0 (legacy)")
check(abs(ratio_for_progress(1.0, 4.0, 0.5) - 2.5) < 1e-9, "sim: legacy midpoint 2.5x")

# pinch: multiplicative from the ratio at gesture start (1x baseline)
def pinch_ratio(start_ratio, scale):
    return start_ratio * (1.0 + (scale - 1.0) / 1.5)


check(abs(pinch_ratio(1.0, 2.0) - 1.6667) < 1e-3, "sim: pinch x2 fingers from 1x")
check(abs(pinch_ratio(2.0, 0.5) - 1.3333) < 1e-3, "sim: pinch in from 2x goes down")
check(pinch_ratio(1.0, 1.0) == 1.0, "sim: no scale change = no zoom change")

# lens presets from physical focals: base = active physical lens (24mm)
def lens_presets(focals, active, mn, mx):
    base = focals[active]
    out = []
    for i, f in enumerate(focals):
        if i == active:
            continue
        ratio = f / base
        if ratio < mn * 0.99 or ratio > mx * 1.01:
            continue
        if abs(ratio - 1.0) < 0.05 or any(abs(r - ratio) < 0.05 for r, _ in out):
            continue
        out.append((ratio, f))
    out.append((1.0, base))
    return sorted(out)


presets = lens_presets([13.0, 24.0, 48.0, 135.0], 1, 0.5, 4.0)
ratios = [round(r, 3) for r, _ in presets]
check(ratios == [0.542, 1.0, 2.0], f"sim: UW/main/tele presets, 135mm/24=5.6x excluded (got {ratios})")
check(lens_presets([24.0], 0, 1.0, 4.0) == [(1.0, 24.0)], "sim: single front lens -> 1x only")
pro_win = lens_presets([13.0, 24.0, 27.0], 1, 0.5, 4.0)
check([round(r, 2) for r, _ in pro_win] == [0.54, 1.0, 1.12], "sim: near-main 27mm lens kept when >=5% away")

# label formatting (mirrors formatZoomRatio)
def fmt(ratio):
    if abs(ratio - 1.0) < 0.005:
        return "1x"
    if ratio < 1.0:
        s = f"{ratio:.2f}".rstrip("0").rstrip(".")
    else:
        s = f"{ratio:.1f}"
        if s.endswith(".0"):
            s = s[:-2]
    return s + "x"


check(fmt(1.0) == "1x" and fmt(0.5) == "0.5x" and fmt(0.542) == "0.54x", "sim: labels below 1x")
check(fmt(2.0) == "2x" and fmt(2.9) == "2.9x" and fmt(1.5) == "1.5x", "sim: labels above 1x")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("ALL OK")
