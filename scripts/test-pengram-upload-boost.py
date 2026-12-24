#!/usr/bin/env python3
"""Matrix-row test: upload speed boost parity with exteraGram.

extera: uploadSpeedBoost -> 512KB chunks for all files + 14 initial requests.
Pengram: budget-fill loop (startUploadRequests) already tops up to
maxRequestsCount, which is scaled by the Task-14 multiplier (cap 32);
this row adds the 512KB chunk floor when the multiplier is on.
slowNetwork always wins (32KB / 1 request) in both apps.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
FAIL = []
def chk(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: FAIL.append(msg)

fu = (ROOT/"TMessagesProj/src/main/java/org/telegram/messenger/FileUploadOperation.java").read_text(encoding="utf-8")
cfg = (ROOT/"TMessagesProj/src/main/java/org/telegram/messenger/PengramConfig.java").read_text(encoding="utf-8")

chk("isBigFile || PengramConfig.getSpeedBoostMultiplier() > 1" in fu, "boosted multiplier -> big chunk floor")
chk("minUploadChunkSlowNetworkSize" in fu and "slowNetwork ?" in fu, "slow network keeps priority over boost")
chk("Math.min(32, maxRequestsCount * PengramConfig.getSpeedBoostMultiplier())" in fu, "maxRequestsCount scaled by multiplier (cap 32)")
chk("private void startUploadRequests()" in fu, "budget-fill loop present (covers extera initial-burst)")
chk("case BOOST_FAST: return 2;" in cfg and "case BOOST_EXTREME: return 4;" in cfg, "multiplier table FAST=2 EXTREME=4")

# behaviour port: chunk floor choice + maxRequestsCount, both apps' rules
MIN, BIG, SLOW = 128, 512, 32
def pengram_floor(slow, big, mult): return SLOW if slow else (BIG if (big or mult > 1) else MIN)
def extera_floor(slow, big, boost): return SLOW if slow else (BIG if (big or boost) else MIN)
table = [
    # slow, big, mult/boost -> floor (must agree with extera given boost == mult>1)
    (True,  False, 4), (True,  True, 4), (False, True, 1), (False, False, 1),
    (False, False, 2), (False, False, 4), (False, True, 2),
]
for slow, big, mult in table:
    got = pengram_floor(slow, big, mult)
    want = extera_floor(slow, big, mult > 1)
    chk(got == want, f"floor slow={slow} big={big} mult={mult}: {got} (extera {want})")
    # chunk must divide 1024KB or be rounded up to a power-of-two divisor (existing code)
    chk(1024 % got == 0, f"floor {got}KB divides 1024KB")

def max_requests(chunk_kb, mult):
    return min(32, (8192 // chunk_kb) * mult)
chk(max_requests(512, 2) == 32, "FAST boosted: 8192/512*2 capped 32")
chk(max_requests(512, 4) == 32, "EXTREME boosted: cap 32")
chk(max_requests(128, 1) == 32, "stock small file: 8192/128=64 -> capped 32 (pre-existing Pengram cap)")
chk(max_requests(512, 1) == 16, "stock big file: 8192/512=16")

print("\nALL OK" if not FAIL else f"\nFAILURES: {len(FAIL)}")
sys.exit(1 if FAIL else 0)
