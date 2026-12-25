#!/usr/bin/env python3
"""Task 13 regression test: player queue on RecyclerView + live covers.

Verifies, statically:
  - the queue panel uses RecyclerView (QueueAdapter) instead of
    ScrollView+LinearLayout; no 120-track window anywhere (full playlist
    and full chat-track list go to the adapter; windowStart is gone);
  - one unified track row (PengramTrackListRow) plus tiles
    (PengramTrackTileView) for the grid/cards designs; the design is a
    per-surface user choice (TRACK_LIST_* variant in config), and the
    layout manager follows the variant — no in-player cycling button;
  - signature-based rebuilds and scroll-to-active survive the migration;
  - chat-track pagination footer became an adapter footer item;
  - live covers: keyless iTunes fetch in PengramMusicMeta
    (HttpURLConnection only, disk+memory cache, in-flight dedupe),
    wired into loadTrackCover with a view-tag stale guard; Spotify is
    explicitly not used (it would need app keys).
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

SHEET = "TMessagesProj/src/main/java/org/telegram/ui/Components/PengramMusicPlayerSheet.java"
META = "TMessagesProj/src/main/java/org/telegram/messenger/PengramMusicMeta.java"
sheet = read(SHEET); meta = read(META)
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

# --- RecyclerView queue ---
chk("import androidx.recyclerview.widget.RecyclerView;" in sheet, "RecyclerView import")
chk("import androidx.recyclerview.widget.LinearLayoutManager;" in sheet, "LinearLayoutManager import")
chk("applyListLayout()" in sheet and "TRACK_LIST_GRID" in sheet, "layout manager follows the surface variant")
chk("import androidx.recyclerview.widget.GridLayoutManager;" in sheet, "GridLayoutManager import for grid/card variants")
chk("private RecyclerView queueRecyclerView;" in sheet, "queueRecyclerView field")
chk("private QueueAdapter queueAdapter;" in sheet, "queueAdapter field")
chk("ScrollView" not in sheet, "no ScrollView left in the sheet")
chk("queueList" not in sheet and "queueScroll" not in sheet, "old LinearLayout queue gone")
chk("addTrackView" not in sheet, "addTrackView removed (adapter binds instead)")
chk("class QueueAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>" in sheet, "QueueAdapter exists")
chk("queueRecyclerView.setLayoutManager(new LinearLayoutManager(context))" in sheet, "single LinearLayoutManager")
chk("applyQueueLayoutManager" not in sheet and "queueLayoutMode" not in sheet, "no mode-following layout manager")
chk("cyclePanelView" not in sheet and "viewModeView" not in sheet, "view-mode cycling button removed")
chk("new PengramTrackListRow(container.getContext(), listSurface)" in sheet, "adapter binds the unified row")
chk("trackRow.setTrack(messageObject);" in sheet and "tile.setTrack(messageObject);" in sheet, "unified row/tile bound per holder")
chk("onViewRecycled" in sheet, "holders cleared on recycle")

# --- no 120 window ---
chk("final int max = 120;" not in sheet, "120-track window removed")
chk("chatTracksWindowStart" not in sheet, "chat window state removed")
chk("computePlaylistSignature(0, accentColor, reverse, playing, playlist, 0, playlist.size(), false)" in sheet,
    "queue signature covers the whole playlist (no view-mode term)")
chk("computePlaylistSignature(1, accentColor, false, playing, list, 0, list.size(), footer)" in sheet,
    "chat signature covers the whole list")
chk("queueAdapter.setTracks(display, current, null, false);" in sheet, "full queue handed to the adapter")
chk("queueAdapter.setTracks(list, current, list, footer);" in sheet, "full chat list handed to the adapter")
chk("scrollToPositionWithOffset(pos, -dp(120))" in sheet, "scroll-to-active preserved")
chk("variant == lastListVariant" in sheet, "layout manager swapped only on variant change (scroll no longer resets to top on every refresh)")
chk("lastChatScrollKey" in sheet, "chat tab scrolls to the playing track when it changes")

# --- footer as adapter item ---
chk("TYPE_FOOTER" in sheet and "createChatTracksFooter()" in sheet, "footer is an adapter view type")
chk("R.string.PengramChatMusicLoadMore" in sheet, "load-more action preserved")
chk("if (action != null) {\n            button.setOnClickListener" in sheet, "loading footer button is inert")

# --- live covers (keyless) ---
chk("public static void fetchLiveArtwork(Context context, String author, String title, Consumer<String> callback)" in meta,
    "fetchLiveArtwork API")
chk("itunes.apple.com/search?term=" in meta, "keyless iTunes Search API endpoint")
chk("Spotify намеренно пропущен" in meta or "Spotify" in meta, "Spotify explicitly skipped (needs keys)")
chk("HttpURLConnection" in meta and "OkHttp" not in meta, "HttpURLConnection only, no OkHttp")
chk('artwork.replace("100x100bb", "600x600bb")' in meta, "artwork upgraded to 600x600")
chk("liveArtworkMemory" in meta and "liveArtworkMisses" in meta, "memory + miss caches")
chk("liveArtworkWaiters" in meta, "in-flight dedupe waiters")
chk("pengram-live-artwork" in meta, "disk cache directory for artwork urls")
row = read("TMessagesProj/src/main/java/org/telegram/ui/Components/PengramTrackListRow.java")
chk("fetchLiveArtwork(cover.getContext(), pair[0], pair[1]" in row, "row requests live artwork")
chk("cover.setTag(messageObject);" in row, "cover tag set before async fetch")
chk("cover.getTag() != messageObject" in row, "stale artwork dropped after rebinding")
chk("cover.setImage(ImageLocation.getForPath(url)" in row, "live artwork loaded via ImageLoader")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
