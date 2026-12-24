#!/usr/bin/env python3
"""Section 4 regression test: pinned proxies (закрепление прокси).

A pinned ProxyInfo survives proxy rotation: ProxyRotationController
never switches away from an available pinned current proxy, prefers
pinned candidates when it does switch, and the pinned flag persists
via proxy list schema V4 (older V2/V3 blobs still load, pinned=false).
UI: action-mode pin button in ProxyListActivity toggles the flag for
the selection (pinning also makes the first pinned proxy current),
pinned rows sort to the top and carry a pin marker.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

sc = read("TMessagesProj/src/main/java/org/telegram/messenger/SharedConfig.java")
rot = read("TMessagesProj/src/main/java/org/telegram/messenger/ProxyRotationController.java")
pla = read("TMessagesProj/src/main/java/org/telegram/ui/ProxyListActivity.java")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

chk("private final static int PROXY_SCHEMA_V4 = 4;" in sc, "schema V4 declared")
chk("PROXY_CURRENT_SCHEMA_VERSION = PROXY_SCHEMA_V4" in sc, "current schema is V4")
chk("public boolean pinned;" in sc, "ProxyInfo.pinned field")
chk("info.pinned = data.readByte(false) != 0;" in sc, "pinned read in schema V4")
chk("version == PROXY_SCHEMA_V4" in sc, "V4 blobs accepted on load")
chk("data.writeByte(pinned ? 1 : 0);" in sc, "pinned serialized")
chk("(o1.pinned ? -400000 : 0)" in sc and "(o2.pinned ? -400000 : 0)" in sc,
    "saveProxyList sorts pinned first")

chk("SharedConfig.currentProxy.pinned" in rot, "rotation checks the pin on current proxy")
chk("currentProxy.available && !SharedConfig.currentProxy.checking" in rot,
    "pinned current blocks switching only while available")
chk("if (o1.pinned != o2.pinned)" in rot, "pinned candidates preferred when switching")

chk("MENU_PIN = 2" in pla, "pin action-mode item id")
chk("R.drawable.chats_pin" in pla, "pin icon used")
chk("case MENU_PIN:" in pla, "pin handler in action-mode click")
chk("info.pinned = !allPinned;" in pla, "pin toggles whole selection")
chk("SharedConfig.saveProxyList();" in pla, "pin persisted immediately")
chk("(o1.pinned ? -400000 : 0)" in pla, "list sorts pinned to the top")
chk('proxyInfo.pinned ? "\\uD83D\\uDCCC "' in pla, "pinned rows carry the marker")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
