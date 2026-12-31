#!/usr/bin/env python3
"""Old unlimited gifts removed from the server catalog but still sold by
gift_id are injected into the stock shop (GiftSheet) exactly like native
catalog entries: cloned from a real donor gift, real sticker-pack
animations, stock SendGiftSheet/buyStarGift flow.

Pins:
0 the embedded table (12 seasonal unlimited gifts, pack DeletedGiftsStickers)
1 injection into StarsController catalog on BOTH load paths (cache + remote),
   dedupe against server ids, donor clone with id/stars/sticker override
2 fabricated gifts are never persisted into the server-catalog DB cache
3 pack loading: MediaDataController cache first, then getStickerSet request,
   stickers refreshed on live clones + starGiftsLoaded reposted
"""
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
FAILED = []


def read(*parts):
    return (ROOT.joinpath(*parts)).read_text(encoding="utf-8")


def check(name, ok, detail=""):
    if ok:
        print(f"PASS {name}")
    else:
        FAILED.append(name)
        print(f"FAIL {name} {detail}")


legacy = read("TMessagesProj", "src", "main", "java", "org", "telegram", "messenger", "PengramLegacyGifts.java")
stars = read("TMessagesProj", "src", "main", "java", "org", "telegram", "ui", "Stars", "StarsController.java")

EXPECTED = [
    (5956217000635139069, 1), (5922558454332916696, 2), (5800655655995968830, 3),
    (5866352046986232958, 4), (5801108895304779062, 5), (5893356958802511476, 6),
    (5935895822435615975, 7), (5969796561943660080, 8), (6026193266406327981, 9),
    (5974210632977745012, 10), (6046178578163303744, 11),
]

# --- 0e. Angel Bear: bundled asset (not in DeletedGiftsStickers) --------------
check("0e angel bear spec is bundled",
      'new Spec(5868290979907241513L, 50, 0, "pengram/gift_5868290979907241513.tgs")' in legacy)
asset = ROOT / "TMessagesProj" / "src" / "main" / "assets" / "pengram" / "gift_5868290979907241513.tgs"
asset_bytes = asset.read_bytes() if asset.exists() else b""
check("0f bundled tgs present and gzipped",
      asset_bytes[:2] == b"\x1f\x8b" and len(asset_bytes) == 52415,
      f"len={len(asset_bytes)}")
check("0g synthetic document id is negative (no server collision)",
      "document.id = -spec.id;" in legacy)
check("0h bundled file written to FileLoader cache name",
      "FileLoader.getAttachFileName(document)" in legacy
      and "FileLoader.MEDIA_DIR_CACHE" in legacy)
check("0i pack refresh skips bundled sticker",
      "if (spec != null && spec.bundledAsset == null)" in legacy)

# --- 0. embedded table --------------------------------------------------------
check("0a sticker pack name", 'STICKER_PACK = "DeletedGiftsStickers"' in legacy)
for gift_id, sticker_number in EXPECTED:
    check(f"0b spec {gift_id} -> #{sticker_number}",
          f"new Spec({gift_id}L, 50, {sticker_number})" in legacy)

# --- 1. injection on both load paths ------------------------------------------
check("1a import in StarsController", "import org.telegram.messenger.PengramLegacyGifts;" in stars)
check("1b inject after cache load", stars.count("PengramLegacyGifts.injectIntoCatalog(currentAccount, gifts);") == 2,
      f"count={stars.count('PengramLegacyGifts.injectIntoCatalog(currentAccount, gifts);')}")
check("1c dedupe against server ids", "existingIds.contains(spec.id)" in legacy)
check("1d donor clone via serialize", "donor.serializeToStream(buffer)" in legacy
      and "StarGift.TLdeserialize" in legacy)
check("1e clone overrides id/stars/sticker", "clone.id = spec.id;" in legacy
      and "clone.stars = spec.price;" in legacy
      and "bundledStickerDocument(spec)" in legacy
      and "stickerFor(account, spec.stickerNumber, donor.sticker)" in legacy)
check("1f clone is a plain unlimited gift", "clone.limited = false;" in legacy
      and "clone.sold_out = false;" in legacy and "clone.convert_stars = 0;" in legacy
      and "clone.attributes = new ArrayList<>();" in legacy)
check("1g inserted at position 11", "INSERT_POSITION = 11" in legacy
      and "Math.min(INSERT_POSITION, gifts.size())" in legacy)

# --- 2. cache stays server-clean ----------------------------------------------
check("2 cache save skips legacy gifts",
      "if (PengramLegacyGifts.isLegacyGiftId(gift.id))" in stars)

# --- 3. pack loading ----------------------------------------------------------
check("3a cache lookup first", "getStickerSetByName(STICKER_PACK)" in legacy)
check("3b network fetch by short name", "TLMethod_messages_getStickerSet" in legacy
      and "input.short_name = STICKER_PACK;" in legacy)
check("3c response short-name verified", "STICKER_PACK.equalsIgnoreCase(set.set.short_name)" in legacy)
check("3d clones refreshed + sheet notified",
      "clone.sticker = sticker;" in legacy
      and "postNotificationName(NotificationCenter.starGiftsLoaded)" in legacy)

print()
if FAILED:
    print(f"{len(FAILED)} FAILED: {FAILED}")
    sys.exit(1)
print("Legacy gifts pins: OK")
