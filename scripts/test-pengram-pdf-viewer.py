#!/usr/bin/env python3
"""Section 4 regression test: in-app PDF viewer (просмотр PDF).

AndroidUtilities.openDocument now routes application/pdf (or .pdf)
documents to PengramPdfActivity when a parent fragment exists; the
fragment renders pages with the platform PdfRenderer into a
fit-width vertical RecyclerView (LRU bitmap cache, tag-guarded
against holder recycling, all renderer access serialized on a lock,
background rendering on Utilities.globalQueue), tap opens a
pinch/pan zoom overlay, back returns to the list, and a broken or
encrypted file falls back to the external viewer. Renderer and
file descriptor are closed in onFragmentDestroy.
"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""

pdf = read("TMessagesProj/src/main/java/org/telegram/ui/PengramPdfActivity.java")
au = read("TMessagesProj/src/main/java/org/telegram/messenger/AndroidUtilities.java")
en = read("TMessagesProj/src/main/res/values/strings.xml")
ru = read("TMessagesProj/src/main/res/values-ru/strings.xml")
fail = []
def chk(cond, msg):
    if not cond: fail.append(msg)
    print(("PASS " if cond else "FAIL ") + msg)

# --- hook in openDocument ---
chk("private static boolean isPdfDocument(TLRPC.Document document, String fileName)" in au,
    "pdf detector helper")
chk('document.mime_type.equalsIgnoreCase("application/pdf")' in au, "mime detection")
chk('endsWith(".pdf")' in au, "extension detection")
chk("new org.telegram.ui.PengramPdfActivity(f," in au, "viewer created in openDocument")
chk("parentFragment.presentFragment(pdfActivity);" in au, "viewer presented")
chk("parentFragment != null && isPdfDocument(document, fileName)" in au,
    "hook gated on parent fragment + pdf")

# --- viewer fragment ---
chk("public class PengramPdfActivity extends BaseFragment" in pdf, "fragment class")
chk("import android.graphics.pdf.PdfRenderer;" in pdf, "platform PdfRenderer import")
chk("new PdfRenderer(openedFd)" in pdf, "renderer opened from file")
chk("ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)" in pdf, "read-only fd")
chk("opened.getPageCount()" in pdf, "page count read")
chk("renderer.openPage(position)" in pdf, "pages opened on demand")
chk("PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY" in pdf, "pages rendered for display")
chk("synchronized (renderLock)" in pdf, "renderer access serialized")
chk("Utilities.globalQueue.postRunnable" in pdf, "rendering off the UI thread")
chk("bitmapCache" in pdf and "removeEldestEntry" in pdf, "LRU bitmap cache")
chk("holder.imageView.getTag()" in pdf, "tag guard against recycled holders")
chk("onViewRecycled" in pdf, "holders cleared on recycle")
chk("ScaleGestureDetector" in pdf, "pinch zoom in overlay")
chk("onDoubleTap" in pdf, "double-tap zoom toggle")
chk("private void openZoom(int position)" in pdf, "zoom overlay opens per page")
chk("private void closeZoom()" in pdf, "zoom overlay closes back to list")
chk("public boolean onBackPressed(boolean invoked)" in pdf, "back leaves zoom first")
chk("public void onFragmentDestroy()" in pdf, "destroy hook")
chk("closeRendererQuietly(renderer, parcelFd)" in pdf, "renderer + fd closed on destroy")
chk("MAX_BITMAP_DIMENSION = 3000" in pdf, "bitmap size capped")
chk("openExternal();" in pdf and "PengramPdfOpenFailed" in pdf,
    "broken pdf falls back to external viewer")
chk("getPageCount() <= 0" not in pdf and 'count <= 0' in pdf, "empty pdf rejected")

for name in ["PengramPdfLoading", "PengramPdfOpenFailed", "PengramPdfOpenExternal", "PengramPdfPage"]:
    chk(f'name="{name}"' in en and f'name="{name}"' in ru, f"string {name} EN+RU")
    chk(f"R.string.{name}" in pdf, f"string {name} referenced")

print()
if fail:
    print(f"{len(fail)} FAILURES:")
    for f in fail: print(" -", f)
    sys.exit(1)
print("ALL OK")
