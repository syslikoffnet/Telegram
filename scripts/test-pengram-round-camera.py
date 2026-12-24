#!/usr/bin/env python3
"""Task 6.3: default round-video camera, flash brightness & warmth."""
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
shared = read("TMessagesProj/src/main/java/org/telegram/utils/settings/SharedSettings.java")
icv = read("TMessagesProj/src/main/java/org/telegram/ui/Components/InstantCameraView2.java")
ctrl = read("TMessagesProj/src/main/java/org/telegram/utils/recorder/round/RoundVideoCameraController.java")
act = read("TMessagesProj/src/main/java/org/telegram/ui/RoundVideoSettingsActivity.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")

for token in [
    "public enum DefaultCamera",
    "LAST",
]:
    check(token in session, f"RoundVideoSession: {token}")

for token in [
    "roundVideoDefaultCamera",
    "RoundVideoSession.DefaultCamera.LAST",
    'IntSetting.of("round_video_flash_brightness", 100)',
    'IntSetting.of("round_video_flash_warmth", 50)',
]:
    check(token in shared, f"SharedSettings: {token}")

for token in [
    "initialCameraFacing()",
    "SharedSettings.roundVideoDefaultCamera.get()",
    "SharedSettings.roundVideoLastCamera.get()",
    ".setInitialFacing(initialCameraFacing())",
]:
    check(token in icv, f"InstantCameraView2: {token}")

for token in [
    "applyFlashTuning(builder)",
    "private void applyFlashTuning",
    "roundVideoFlashBrightness.get()",
    "roundVideoFlashWarmth.get()",
    "FLASH_INFO_STRENGTH_MAXIMUM_LEVEL",
    "turnOnTorchWithStrengthLevel(cameraId, level)",
    "CONTROL_AE_EXPOSURE_COMPENSATION",
    "CONTROL_AWB_MODE_OFF",
    "COLOR_CORRECTION_GAINS",
    "COLOR_CORRECTION_MODE_FAST",
    "applyFlashExposureCompensation",
]:
    check(token in ctrl, f"RoundVideoCameraController: {token}")

# gains key type: CaptureRequest.COLOR_CORRECTION_GAINS is Key<RggbChannelVector>
# in the real SDK; Rational[] / Rational.of() / Key.create() do not compile there.
check("new RggbChannelVector(rGain, 1f, 1f, bGain)" in ctrl, "RggbChannelVector gains")
check("Rational.of(" not in ctrl, "no Rational.of (not in SDK)")
check("CaptureRequest.Key.create" not in ctrl, "no Key.create (not in SDK)")
check("COLOR_CORRECTION_GAINS, new Rational" not in ctrl, "no Rational[] gains (wrong key type)")

# stock paths preserved
check("CaptureRequest.FLASH_MODE_TORCH" in ctrl, "stock torch mode preserved")
check("applyStabilization(builder, selection.characteristics)" in ctrl, "stabilization (6.2) preserved")

for token in [
    "ROW_DEFAULT_CAMERA",
    "ROW_FLASH_BRIGHTNESS",
    "ROW_FLASH_WARMTH",
    "ROW_CAMERA_HEADER",
    "showSliderChoice",
    "SharedSettings.roundVideoFlashBrightness.set(value)",
    "SharedSettings.roundVideoFlashWarmth.set(value)",
    "RoundVideoSession.DefaultCamera.values()[index]",
    "defaultCameraLabel",
]:
    check(token in act, f"RoundVideoSettingsActivity: {token}")

for name in ["RoundVideoCameraHeader", "RoundVideoDefaultCamera", "RoundVideoDefaultCameraLast",
             "RoundVideoFrontCamera", "RoundVideoBackCamera", "RoundVideoFlashBrightness",
             "RoundVideoFlashWarmth", "RoundVideoCameraInfo", "RoundVideoSettings",
             "RoundVideoGeneral", "RoundVideoCompositionInfo"]:
    check(f'name="{name}"' in en, f"EN string {name}")
    check(f'name="{name}"' in ru, f"RU string {name}")

# brightness mapping simulation (mirrors Java): 100 -> 0 EV, 0 -> -2 EV, clamped by range
def ev_steps(brightness, ev_per_step, lo, hi):
    desired = -(100 - brightness) / 100 * 2.0
    steps = round(desired / ev_per_step)
    return max(lo, min(hi, steps))

check(ev_steps(100, 1/3, -6, 6) == 0, "sim: 100% = 0 EV")
check(ev_steps(50, 1/3, -6, 6) == -3, "sim: 50% = -1 EV in thirds")
check(ev_steps(0, 1/3, -6, 6) == -6, "sim: 0% = -2 EV clamped to range")
check(ev_steps(0, 0.5, -2, 2) == -2, "sim: coarse step clamps to range")

# warmth gains simulation (mirrors Java)
def gains(warmth):
    t = (warmth - 50) / 50
    return (1 + max(0.0, t) * 0.6, 1.0, 1.0, 1 + max(0.0, -t) * 0.6)

check(gains(50) == (1.0, 1.0, 1.0, 1.0), "sim: neutral warmth = unity gains")
check(abs(gains(100)[0] - 1.6) < 1e-9 and gains(100)[3] == 1.0, "sim: max warmth boosts red only")
check(abs(gains(0)[3] - 1.6) < 1e-9 and gains(0)[0] == 1.0, "sim: max coldness boosts blue only")

print()
if failures:
    print(f"{len(failures)} FAILURES")
    sys.exit(1)
print("ALL OK")
