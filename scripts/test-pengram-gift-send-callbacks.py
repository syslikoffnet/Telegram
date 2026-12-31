#!/usr/bin/env python3
"""Guard the gift-send path against dropped callbacks (infinite loading on send).

buyStarGift must answer its whenDone on every path, getBalance must never drop a
loaded callback (queued while a request is in flight, answered immediately when
the balance is fresh), and the sheets must have watchdogs so a lost answer can
never spin forever.
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
stars = (ROOT / "TMessagesProj/src/main/java/org/telegram/ui/Stars/StarsController.java").read_text()
send_sheet = (ROOT / "TMessagesProj/src/main/java/org/telegram/ui/Gifts/SendGiftSheet.java").read_text()
gift_sheet = (ROOT / "TMessagesProj/src/main/java/org/telegram/ui/Gifts/GiftSheet.java").read_text()

# getBalance: callbacks are queued while a request is in flight, drained on answer,
# and answered immediately when the balance is already fresh
assert "private final ArrayList<Runnable> balanceCallbacks" in stars
assert stars.count("balanceCallbacks.add(loaded)") == 2
assert "balanceCallbacks.clear();" in stars
assert "AndroidUtilities.runOnUIThread(loaded);" in stars
assert "balanceLoadingSince" in stars  # a stuck in-flight balance request resets

# every gift==null early return answers its callback
guard = "if (gift == null || context == null) {"
assert stars.count(guard) == 3  # buyStarGift, getResellingGiftForm, buyResellingGift
for m in re.finditer(re.escape(guard), stars):
    snippet = stars[m.start():m.start() + 220]
    assert "whenDone.run" in snippet, snippet[:120]

# the payment-form answers are null-guarded on both gift paths
guarded_form = 'bulletinError(err, "NO_PAYMENT_FORM");\n                if (whenDone != null) {'
assert stars.count(guarded_form) == 2

# SendGiftSheet: the send button gets a watchdog back if a purchase never answers
buy = send_sheet.split("private void buyStarGift() {", 1)[1].split("private void buyPremiumTier()", 1)[0]
assert "finished[0] = true;" in buy
assert "}, 30000);" in buy
assert "button.setLoading(false);" in buy

# GiftSheet locked-gift check: unknown results and a stuck spinner both answer
assert '"FAILED_CHECK_CAN_SEND_GIFT"' in gift_sheet
assert '"CHECK_CAN_SEND_GIFT_TIMEOUT"' in gift_sheet
assert "progressDialog.isShowing()" in gift_sheet

print("gift-send callback regression checks passed")
