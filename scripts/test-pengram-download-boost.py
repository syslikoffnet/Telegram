#!/usr/bin/env python3
"""Task 14 regression test: download speed boost reaches the native budget.

Background (code audit): the Java multiplier (1/2/4) only widened the
Java-side request window (FileLoadOperation.updateDownloadByteBudget),
but the native DownloadRequestBudget capped in-flight bytes per DC at
2MB (free) / 16MB (premium) without ever seeing the multiplier — the
boost was a placebo for downloads. The prescribed fix is applied here:

  - DownloadRequestBudget takes the multiplier and scales its limit
    (clamped 1..4), both scheduling passes construct it with the member;
  - the multiplier travels Java -> JNI (native_pengramSetDownloadBoost,
    mirroring native_pengramSetPlatform) and is pushed at init and on
    every settings change for logged-in accounts;
  - FLOOD_WAIT on a download rolls the boost one level down
    (EXTREME -> FAST -> OFF) via PengramConfig.rollbackSpeedBoostOnFloodWait,
    hooked into FileLoadOperation.processRequestResult.

Note: an on-device 500MB speed measurement (off/x2/x4) is still required
to quantify the gain; this test pins the wiring that makes any gain possible.
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

BUDGET = "TMessagesProj/jni/tgnet/DownloadRequestBudget.h"
CM_H = "TMessagesProj/jni/tgnet/ConnectionsManager.h"
CM_CPP = "TMessagesProj/jni/tgnet/ConnectionsManager.cpp"
CM_ENG = "TMessagesProj/jni/tgnet/ConnectionsManagerEngine.cpp"
WRAP = "TMessagesProj/jni/TgNetWrapper.cpp"
CM_JAVA = "TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java"
CONFIG = "TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java"
FLO = "TMessagesProj/src/main/java/org/telegram/messenger/FileLoadOperation.java"

budget, cmh, cmcpp, cmeng, wrap, cmjava, config, flo = (
    read(BUDGET), read(CM_H), read(CM_CPP), read(CM_ENG), read(WRAP), read(CM_JAVA), read(CONFIG), read(FLO))
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

# --- native budget scales with the multiplier ---
chk("explicit DownloadRequestBudget(bool premium, uint32_t multiplier = 1)" in budget,
    "budget constructor takes the multiplier")
chk("(premium ? 16u : 2u) * 1024 * 1024 * clampMultiplier(multiplier)" in budget,
    "limit scales by the multiplier")
chk("multiplier < 1 ? 1 : (multiplier > 4 ? 4 : multiplier)" in budget, "multiplier clamped to [1,4]")
chk("void setDownloadBoostMultiplier(uint32_t multiplier);" in cmh, "ConnectionsManager setter declared")
chk("uint32_t downloadBoostMultiplier = 1;" in cmh, "multiplier member defaults to 1")
chk("void ConnectionsManager::setDownloadBoostMultiplier(uint32_t multiplier)" in cmcpp, "setter implemented")
chk("downloadBoostMultiplier = multiplier < 1 ? 1 : (multiplier > 4 ? 4 : multiplier);" in cmcpp,
    "setter clamps like the budget")
chk(cmcpp.count("DownloadRequestBudget downloadBudget(currentUserPremium, downloadBoostMultiplier);") == 0,
    "manager scheduling pass removed upstream (13.5.0: engine is the only scheduler)")
chk(cmeng.count("DownloadRequestBudget downloadBudget(currentUserPremium, downloadBoostMultiplier);") == 1,
    "engine scheduling pass uses the multiplier")
chk("DownloadRequestBudget downloadBudget(currentUserPremium);" not in cmcpp + cmeng,
    "no unscaled budget constructions left")

# --- JNI plumbing (mirrors native_pengramSetPlatform) ---
chk("void pengramSetDownloadBoost(JNIEnv *env, jclass c, jint instanceNum, jint multiplier)" in wrap,
    "JNI entry point exists")
chk("setDownloadBoostMultiplier(multiplier < 1 ? 1 : (uint32_t) multiplier)" in wrap,
    "JNI forwards to the manager")
chk('{"native_pengramSetDownloadBoost", "(II)V", (void *) pengramSetDownloadBoost}' in wrap,
    "JNI method registered")
chk("public static native void native_pengramSetDownloadBoost(int currentAccount, int multiplier);" in cmjava,
    "Java native declaration")
chk("native_pengramSetDownloadBoost(currentAccount, org.telegram.messenger.PengramConfig.getSpeedBoostMultiplier());" in cmjava,
    "boost pushed right after init")

# --- config: push on change + FLOOD_WAIT rollback ---
chk("pushSpeedBoostToNative();" in config, "setSpeedBoost pushes to native")
chk("ConnectionsManager.native_pengramSetDownloadBoost(a, multiplier)" in config,
    "push iterates accounts")
chk("UserConfig.getInstance(a).getClientUserId() != 0" in config, "push only for logged-in accounts")
chk("public static void rollbackSpeedBoostOnFloodWait()" in config, "rollback helper exists")
chk("speedBoost == BOOST_EXTREME ? BOOST_FAST" in config and "speedBoost == BOOST_FAST ? BOOST_OFF" in config,
    "rollback steps one level down")
chk("setSpeedBoost(lowered);" in config, "rollback persists + pushes")

# --- download error path triggers the rollback ---
chk('error.text.contains("FLOOD_WAIT")' in flo, "FLOOD_WAIT detected in FileLoadOperation")
chk("PengramConfig.rollbackSpeedBoostOnFloodWait();" in flo, "rollback hooked into processRequestResult")
proc = re.search(r"protected boolean processRequestResult\(RequestInfo requestInfo, TLRPC\.TL_error error\) \{(.{0,1400})", flo, re.S)
chk(bool(proc) and "rollbackSpeedBoostOnFloodWait" in proc.group(1),
    "hook sits at the top of the central error entry")

# --- Java window still multiplies (both halves of the boost) ---
chk("byteBudget *= boost;" in flo, "Java byte window still scaled (aligned with native)")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
