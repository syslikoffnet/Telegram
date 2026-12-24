package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pengram: встроенный просмотр PDF на системном PdfRenderer.
 * Страницы — вертикальный список в разрешении экрана (как лента),
 * тап по странице открывает её крупно с щипком и панорамой.
 * Битый/зашифрованный файл честно уходит во внешний просмотрщик.
 */
public class PengramPdfActivity extends BaseFragment {

    private static final int MENU_EXTERNAL = 1;
    private static final int MAX_BITMAP_DIMENSION = 3000;
    private static final int CACHE_MAX_ENTRIES = 8;

    private final File file;
    private final String title;

    private FrameLayout contentView;
    private RecyclerView listView;
    private LinearLayoutManager layoutManager;
    private PageAdapter adapter;
    private TextView statusView;

    private FrameLayout zoomContainer;
    private ImageView zoomImage;
    private Bitmap zoomBitmap;
    private final Matrix zoomMatrix = new Matrix();
    private float zoomFactor = 1f;
    private int zoomPage = -1;
    private ScaleGestureDetector scaleDetector;
    private GestureDetector doubleTapDetector;
    private float lastTouchX;
    private float lastTouchY;

    private PdfRenderer renderer;
    private ParcelFileDescriptor parcelFd;
    private final Object renderLock = new Object();
    private int pageCount;
    private float[] pageAspects;
    private boolean destroyed;
    private int lastSubtitlePage = -1;

    private final LinkedHashMap<Integer, Bitmap> bitmapCache = new LinkedHashMap<Integer, Bitmap>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Bitmap> eldest) {
            boolean remove = size() > CACHE_MAX_ENTRIES;
            if (remove && eldest.getValue() != null) {
                eldest.getValue().recycle();
            }
            return remove;
        }
    };

    public PengramPdfActivity(File file, String title) {
        this.file = file;
        this.title = title;
    }

    @Override
    public View createView(Context context) {
        hasOwnBackground = true;
        actionBar.setAddToContainer(false);
        actionBar.setCastShadows(false);
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setOccupyStatusBar(true);
        actionBar.setBackgroundColor(getThemedColor(Theme.key_actionBarDefault));
        actionBar.setTitle(!TextUtils.isEmpty(title) ? title : (file != null ? file.getName() : ""));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    if (zoomPage >= 0) {
                        closeZoom();
                    } else {
                        finishFragment();
                    }
                } else if (id == MENU_EXTERNAL) {
                    openExternal();
                }
            }
        });
        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_EXTERNAL, R.drawable.msg_share)
                .setContentDescription(getString(R.string.PengramPdfOpenExternal));

        contentView = new FrameLayout(context);
        contentView.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        fragmentView = contentView;

        listView = new RecyclerView(context);
        listView.setClipToPadding(false);
        listView.setPadding(0, ActionBar.getCurrentActionBarHeight() + AndroidUtilities.statusBarHeight + dp(4), 0, dp(8));
        listView.setItemAnimator(null);
        layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
        listView.setLayoutManager(layoutManager);
        adapter = new PageAdapter();
        listView.setAdapter(adapter);
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                updateSubtitleFromScroll();
            }
        });
        contentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));

        statusView = new TextView(context);
        statusView.setGravity(Gravity.CENTER);
        statusView.setTextSize(15);
        statusView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        statusView.setText(getString(R.string.PengramPdfLoading));
        contentView.addView(statusView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        buildZoomOverlay(context);
        contentView.addView(actionBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        startOpen();
        return fragmentView;
    }

    private void buildZoomOverlay(Context context) {
        zoomContainer = new FrameLayout(context);
        zoomContainer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        zoomContainer.setVisibility(View.GONE);
        zoomImage = new ImageView(context);
        zoomImage.setScaleType(ImageView.ScaleType.MATRIX);
        zoomContainer.addView(zoomImage, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (zoomBitmap == null) {
                    return true;
                }
                float factor = detector.getScaleFactor();
                float nextZoom = Math.max(1f, Math.min(6f, zoomFactor * factor));
                factor = nextZoom / zoomFactor;
                zoomFactor = nextZoom;
                zoomMatrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                clampZoomMatrix();
                zoomImage.setImageMatrix(zoomMatrix);
                return true;
            }
        });
        doubleTapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (zoomBitmap == null) {
                    return true;
                }
                if (zoomFactor > 1.05f) {
                    resetZoomMatrix();
                } else {
                    zoomMatrix.postScale(2.5f, 2.5f, e.getX(), e.getY());
                    zoomFactor = 2.5f;
                    clampZoomMatrix();
                    zoomImage.setImageMatrix(zoomMatrix);
                }
                return true;
            }
        });
        zoomImage.setOnTouchListener((view, event) -> {
            scaleDetector.onTouchEvent(event);
            doubleTapDetector.onTouchEvent(event);
            final int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                lastTouchX = event.getX();
                lastTouchY = event.getY();
            } else if (action == MotionEvent.ACTION_MOVE && zoomFactor > 1.01f && !scaleDetector.isInProgress()) {
                zoomMatrix.postTranslate(event.getX() - lastTouchX, event.getY() - lastTouchY);
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                clampZoomMatrix();
                zoomImage.setImageMatrix(zoomMatrix);
            }
            return true;
        });
        contentView.addView(zoomContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));
    }

    private void resetZoomMatrix() {
        if (zoomBitmap == null || zoomImage.getWidth() == 0 || zoomImage.getHeight() == 0) {
            return;
        }
        final float fit = Math.min(
                zoomImage.getWidth() / (float) zoomBitmap.getWidth(),
                zoomImage.getHeight() / (float) zoomBitmap.getHeight());
        zoomFactor = 1f;
        zoomMatrix.reset();
        zoomMatrix.postScale(fit, fit);
        zoomMatrix.postTranslate(
                (zoomImage.getWidth() - zoomBitmap.getWidth() * fit) / 2f,
                (zoomImage.getHeight() - zoomBitmap.getHeight() * fit) / 2f);
        zoomImage.setImageMatrix(zoomMatrix);
    }

    private void clampZoomMatrix() {
        if (zoomBitmap == null) {
            return;
        }
        final RectF rect = new RectF(0, 0, zoomBitmap.getWidth(), zoomBitmap.getHeight());
        zoomMatrix.mapRect(rect);
        final float viewW = zoomImage.getWidth();
        final float viewH = zoomImage.getHeight();
        float dx = 0, dy = 0;
        if (rect.width() <= viewW) {
            dx = (viewW - rect.width()) / 2f - rect.left;
        } else if (rect.left > 0) {
            dx = -rect.left;
        } else if (rect.right < viewW) {
            dx = viewW - rect.right;
        }
        if (rect.height() <= viewH) {
            dy = (viewH - rect.height()) / 2f - rect.top;
        } else if (rect.top > 0) {
            dy = -rect.top;
        } else if (rect.bottom < viewH) {
            dy = viewH - rect.bottom;
        }
        if (dx != 0 || dy != 0) {
            zoomMatrix.postTranslate(dx, dy);
        }
    }

    private void startOpen() {
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            PdfRenderer opened = null;
            ParcelFileDescriptor openedFd = null;
            int count = 0;
            float[] aspects = null;
            try {
                if (file == null || !file.exists() || file.length() == 0) {
                    throw new IOException("pdf file missing");
                }
                openedFd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                opened = new PdfRenderer(openedFd);
                count = opened.getPageCount();
                if (count <= 0) {
                    throw new IOException("pdf has no pages");
                }
                aspects = new float[count];
                for (int i = 0; i < count; i++) {
                    synchronized (renderLock) {
                        PdfRenderer.Page page = opened.openPage(i);
                        float w = page.getWidth();
                        float h = page.getHeight();
                        page.close();
                        aspects[i] = w > 0 && h > 0 ? h / w : 1.414f;
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
                error = e.getMessage();
                if (opened != null) {
                    try { opened.close(); } catch (Throwable ignore) {}
                    opened = null;
                }
                if (openedFd != null) {
                    try { openedFd.close(); } catch (Throwable ignore) {}
                    openedFd = null;
                }
            }
            final PdfRenderer finalRenderer = opened;
            final ParcelFileDescriptor finalFd = openedFd;
            final int finalCount = count;
            final float[] finalAspects = aspects;
            final String finalError = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) {
                    closeRendererQuietly(finalRenderer, finalFd);
                    return;
                }
                if (finalError != null || finalRenderer == null) {
                    if (statusView != null) {
                        statusView.setText(getString(R.string.PengramPdfOpenFailed));
                    }
                    openExternal();
                    finishFragment();
                    return;
                }
                synchronized (renderLock) {
                    renderer = finalRenderer;
                    parcelFd = finalFd;
                    pageCount = finalCount;
                    pageAspects = finalAspects;
                }
                if (statusView != null) {
                    statusView.setVisibility(View.GONE);
                }
                if (adapter != null) {
                    adapter.notifyDataSetChanged();
                }
                updateSubtitle(0);
            });
        });
    }

    private void closeRendererQuietly(PdfRenderer toClose, ParcelFileDescriptor fd) {
        if (toClose != null) {
            try { toClose.close(); } catch (Throwable ignore) {}
        }
        if (fd != null) {
            try { fd.close(); } catch (Throwable ignore) {}
        }
    }

    private int listWidthPx() {
        int width = listView != null ? listView.getWidth() : 0;
        if (width <= 0) {
            width = AndroidUtilities.displaySize.x;
        }
        return width > 0 ? width : 1080;
    }

    /** Рендер одной страницы в битмап шириной targetWidthPx; только фоновый поток, под локом рендерера. */
    private Bitmap renderPageBitmap(int position, int targetWidthPx) {
        synchronized (renderLock) {
            if (destroyed || renderer == null || position < 0 || position >= pageCount) {
                return null;
            }
            float aspect = pageAspects != null && position < pageAspects.length ? pageAspects[position] : 1.414f;
            int w = Math.max(1, targetWidthPx);
            int h = Math.max(1, Math.round(w * aspect));
            final int maxDim = Math.max(w, h);
            if (maxDim > MAX_BITMAP_DIMENSION) {
                float scale = MAX_BITMAP_DIMENSION / (float) maxDim;
                w = Math.max(1, Math.round(w * scale));
                h = Math.max(1, Math.round(h * scale));
            }
            PdfRenderer.Page page = null;
            Bitmap bitmap = null;
            try {
                page = renderer.openPage(position);
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                Matrix matrix = new Matrix();
                matrix.postScale(w / page.getWidth(), h / page.getHeight());
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            } catch (Throwable e) {
                FileLog.e(e);
                if (bitmap != null) {
                    bitmap.recycle();
                }
                return null;
            } finally {
                if (page != null) {
                    try { page.close(); } catch (Throwable ignore) {}
                }
            }
        }
    }

    private void updateSubtitleFromScroll() {
        if (layoutManager == null || pageCount <= 0 || zoomPage >= 0) {
            return;
        }
        int first = layoutManager.findFirstVisibleItemPosition();
        if (first != RecyclerView.NO_POSITION) {
            updateSubtitle(first);
        }
    }

    private void updateSubtitle(int zeroBasedPage) {
        if (zeroBasedPage == lastSubtitlePage || pageCount <= 0) {
            return;
        }
        lastSubtitlePage = zeroBasedPage;
        actionBar.setSubtitle(LocaleController.formatString("PengramPdfPage", R.string.PengramPdfPage,
                String.format(Locale.US, "%d / %d", zeroBasedPage + 1, pageCount)));
    }

    private void openZoom(int position) {
        if (position < 0 || position >= pageCount || destroyed) {
            return;
        }
        zoomPage = position;
        lastSubtitlePage = -1;
        updateSubtitle(position);
        zoomContainer.setVisibility(View.VISIBLE);
        listView.setVisibility(View.GONE);
        zoomImage.setImageBitmap(null);
        if (zoomBitmap != null) {
            zoomBitmap.recycle();
            zoomBitmap = null;
        }
        final int targetWidth = listWidthPx() * 2;
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bitmap = renderPageBitmap(position, targetWidth);
            if (bitmap == null) {
                return;
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || zoomPage != position) {
                    bitmap.recycle();
                    return;
                }
                zoomBitmap = bitmap;
                zoomImage.setImageBitmap(bitmap);
                resetZoomMatrix();
            });
        });
    }

    private void closeZoom() {
        final int page = zoomPage;
        zoomPage = -1;
        zoomContainer.setVisibility(View.GONE);
        listView.setVisibility(View.VISIBLE);
        zoomImage.setImageBitmap(null);
        if (zoomBitmap != null) {
            zoomBitmap.recycle();
            zoomBitmap = null;
        }
        if (page >= 0 && layoutManager != null) {
            layoutManager.scrollToPosition(page);
            lastSubtitlePage = -1;
            updateSubtitle(page);
        }
    }

    private void openExternal() {
        try {
            if (file == null || !file.exists() || getParentActivity() == null) {
                return;
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= 24) {
                intent.setDataAndType(FileProvider.getUriForFile(getParentActivity(),
                        ApplicationLoader.getApplicationId() + ".provider", file), "application/pdf");
            } else {
                intent.setDataAndType(Uri.fromFile(file), "application/pdf");
            }
            getParentActivity().startActivity(intent);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (zoomPage >= 0) {
            closeZoom();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        destroyed = true;
        synchronized (renderLock) {
            closeRendererQuietly(renderer, parcelFd);
            renderer = null;
            parcelFd = null;
        }
        synchronized (bitmapCache) {
            for (Bitmap bitmap : bitmapCache.values()) {
                if (bitmap != null) {
                    bitmap.recycle();
                }
            }
            bitmapCache.clear();
        }
        if (zoomBitmap != null) {
            zoomBitmap.recycle();
            zoomBitmap = null;
        }
        if (zoomImage != null) {
            zoomImage.setImageBitmap(null);
        }
    }

    private class PageHolder extends RecyclerView.ViewHolder {
        final ImageView imageView;

        PageHolder(ImageView imageView) {
            super(imageView);
            this.imageView = imageView;
        }
    }

    private class PageAdapter extends RecyclerView.Adapter<PageHolder> {
        @Override
        public int getItemCount() {
            return pageCount;
        }

        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView imageView = new ImageView(parent.getContext());
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setBackgroundColor(Color.WHITE);
            imageView.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new PageHolder(imageView);
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
            float aspect = pageAspects != null && position < pageAspects.length ? pageAspects[position] : 1.414f;
            int width = listWidthPx();
            int height = Math.max(1, Math.round(width * aspect));
            ViewGroup.LayoutParams params = holder.itemView.getLayoutParams();
            if (params.height != height) {
                params.height = height;
                holder.itemView.setLayoutParams(params);
            }
            holder.imageView.setTag(position);
            holder.imageView.setOnClickListener(v -> openZoom(position));
            Bitmap cached;
            synchronized (bitmapCache) {
                cached = bitmapCache.get(position);
            }
            if (cached != null && !cached.isRecycled()) {
                holder.imageView.setImageBitmap(cached);
                return;
            }
            holder.imageView.setImageBitmap(null);
            final int page = position;
            Utilities.globalQueue.postRunnable(() -> {
                Bitmap bitmap = renderPageBitmap(page, listWidthPx());
                if (bitmap == null) {
                    return;
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) {
                        bitmap.recycle();
                        return;
                    }
                    synchronized (bitmapCache) {
                        Bitmap previous = bitmapCache.put(page, bitmap);
                        if (previous != null && previous != bitmap) {
                            previous.recycle();
                        }
                    }
                    Object tag = holder.imageView.getTag();
                    if (tag instanceof Integer && ((Integer) tag) == page) {
                        holder.imageView.setImageBitmap(bitmap);
                    }
                });
            });
        }

        @Override
        public void onViewRecycled(@NonNull PageHolder holder) {
            holder.imageView.setTag(null);
            holder.imageView.setImageBitmap(null);
            holder.imageView.setOnClickListener(null);
        }
    }
}
