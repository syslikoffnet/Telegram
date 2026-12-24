package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PengramConfig;

import java.util.Random;

/**
 * Pengram: красивое исчезновение сообщения.
 * Снимок сообщения разбивается на клетки, и каждая клетка живёт своей жизнью —
 * улетает пылью, сгорает, осыпается осколками, схлопывается или растворяется.
 * Всё рисуется одним битмапом, поэтому эффект не грузит ни чат, ни список.
 */
public class PengramDeleteEffectView extends View {

    private static final int GRID_X = 16;
    private static final int GRID_Y = 11;

    private final Bitmap bitmap;
    private final int effect;
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    /** огонь: путь и градиент готовятся один раз, в кадре ничего не создаётся */
    private final android.graphics.Path firePath = new android.graphics.Path();
    private final android.graphics.Matrix fireMatrix = new android.graphics.Matrix();
    private final android.graphics.LinearGradient fireShader = new android.graphics.LinearGradient(
            0, -AndroidUtilities.dp(10), 0, AndroidUtilities.dp(22),
            new int[]{0x00FFC46B, 0xFFFFE9A8, 0xFFFF8A1F, 0x00FF5A00},
            new float[]{0f, 0.28f, 0.6f, 1f},
            android.graphics.Shader.TileMode.CLAMP);

    /** кромка «шторки» и цветовой развал «помех» — создаются один раз */
    private final android.graphics.Matrix sweepMatrix = new android.graphics.Matrix();
    private final android.graphics.LinearGradient sweepShader = new android.graphics.LinearGradient(
            0, 0, AndroidUtilities.dp(26), 0,
            new int[]{0x00FFFFFF, 0x55FFD9A0, 0xFFFFF0D0},
            new float[]{0f, 0.65f, 1f}, android.graphics.Shader.TileMode.CLAMP);
    private final android.graphics.ColorFilter glitchRed =
            new android.graphics.PorterDuffColorFilter(0xFFFF4D4D, android.graphics.PorterDuff.Mode.MULTIPLY);
    private final android.graphics.ColorFilter glitchCyan =
            new android.graphics.PorterDuffColorFilter(0xFF4DF2FF, android.graphics.PorterDuff.Mode.MULTIPLY);

    /** dp считаются один раз: в цикле по клеткам это были сотни вызовов за кадр */
    private final float dp6 = AndroidUtilities.dp(6);
    private final float dp16 = AndroidUtilities.dp(16);
    private final float dp18 = AndroidUtilities.dp(18);
    private final float dp34 = AndroidUtilities.dp(34);
    private final float dp60 = AndroidUtilities.dp(60);
    private final float dp70 = AndroidUtilities.dp(70);
    private final float dp80 = AndroidUtilities.dp(80);
    private final float dp90 = AndroidUtilities.dp(90);
    private final float dp110 = AndroidUtilities.dp(110);

    private final float[] cellSeed;
    private final float[] cellAngle;
    private final float[] cellSpeed;
    private final float[] cellDelay;

    private long startTime;
    /** пауза перед началом: из неё складывается «волна», когда удаляется сразу пачка сообщений */
    private long startDelay;
    private final long duration;
    private Runnable whenDone;
    private boolean finished;

    /** где внутри себя рисуем снимок — сам вид растянут на весь экран чата */
    private float originX;
    private float originY;
    /** то же самое, но в координатах окна: не зависит от того, куда контейнер положил накладку */
    private float windowX;
    private float windowY;
    private final RectF windowClip = new RectF();
    private final int[] selfAt = new int[2];
    private final int bmpW;
    private final int bmpH;
    /** за пределы списка сообщений эффект не выходит никогда */
    private final RectF bounds = new RectF();
    private boolean hasBounds;

    // ----- «пазл»: куски с замками, собранные один раз при создании -----
    private android.graphics.Path[] piecePaths;
    private float[] pieceX;
    private float[] pieceY;
    private float[] pieceCx;
    private float[] pieceCy;
    private float[] pieceDelay;
    private float[] pieceVx;
    private float[] pieceVy;
    private float[] pieceSpin;
    private int pieceCols;
    private int pieceRows;
    private float[] pieceW;          // размер куска: у Вороного ячейки разные
    private float[] pieceH;
    private float[] pieceFlip;       // «кувырок» осколка в 3D

    // --- Minecraft-блоки ---
    private final Paint pixelPaint = new Paint();   // ни сглаживания, ни фильтрации: кубик остаётся кубиком
    private float voxelSize;
    private int voxelCols;
    private int voxelRows;
    private boolean[] voxelOn;
    private float[] voxelVx;
    private float[] voxelVy;
    private float[] voxelDelay;
    private float[] voxelSeed;
    private float[] partX;
    private float[] partY;
    private float[] partVx;
    private float[] partVy;
    private float[] partSize;
    private float[] partDelay;
    private int[] partColor;

    // --- портальная пушка ---
    private final RectF oval = new RectF();
    private float portalAx, portalAy, portalArx, portalAry;
    private float portalBx, portalBy, portalBrx, portalBry;
    private float[] sparkAngle;
    private float[] sparkRadius;
    private float[] sparkSpeed;
    private float[] sparkSize;

    // --- стекло (Вороной) ---
    private android.graphics.Path crackPath;

    /** если список едет во время эффекта, картинка едет вместе с ним */
    private androidx.recyclerview.widget.RecyclerView followList;
    private androidx.recyclerview.widget.RecyclerView.OnScrollListener scrollListener;

    public PengramDeleteEffectView(Context context, Bitmap bitmap, int effect) {
        super(context);
        this.bitmap = bitmap;
        this.effect = effect;
        this.bmpW = bitmap == null ? 0 : bitmap.getWidth();
        this.bmpH = bitmap == null ? 0 : bitmap.getHeight();
        this.duration = durationOf(effect);
        final int count = GRID_X * GRID_Y;
        cellSeed = new float[count];
        cellAngle = new float[count];
        cellSpeed = new float[count];
        cellDelay = new float[count];
        for (int a = 0; a < count; ++a) {
            final int cx = a % GRID_X;
            final int cy = a / GRID_X;
            cellSeed[a] = random.nextFloat();
            cellAngle[a] = (random.nextFloat() - 0.5f) * 2f;
            cellSpeed[a] = 0.6f + random.nextFloat() * 0.8f;
            switch (effect) {
                case PengramConfig.DELETE_EFFECT_DUST:
                    cellDelay[a] = cx / (float) GRID_X * 0.45f + cellSeed[a] * 0.12f;
                    break;
                case PengramConfig.DELETE_EFFECT_BURN:
                    cellDelay[a] = (1f - cy / (float) GRID_Y) * 0.55f + cellSeed[a] * 0.08f;
                    break;
                case PengramConfig.DELETE_EFFECT_DISSOLVE:
                case PengramConfig.DELETE_EFFECT_PIXELATE:
                    cellDelay[a] = cellSeed[a] * 0.55f;
                    break;
                case PengramConfig.DELETE_EFFECT_SHATTER:
                    cellDelay[a] = cellSeed[a] * 0.12f;
                    break;
                case PengramConfig.DELETE_EFFECT_TNT: {
                    // волна идёт от центра: ближние куски срывает первыми
                    final float dx = (cx + 0.5f) / GRID_X - 0.5f;
                    final float dy = (cy + 0.5f) / GRID_Y - 0.5f;
                    cellDelay[a] = 0.04f + Math.min(0.26f, (float) Math.hypot(dx, dy) * 0.42f);
                    break;
                }
                case PengramConfig.DELETE_EFFECT_PORTAL:
                    cellDelay[a] = cellSeed[a] * 0.16f;
                    break;
                case PengramConfig.DELETE_EFFECT_PORTAL_BLOCKS: {
                    // Портал по крупинкам съедает сообщение от краёв к центру.
                    final float edge = Math.min(Math.min(cx, GRID_X - 1 - cx), Math.min(cy, GRID_Y - 1 - cy));
                    cellDelay[a] = Math.min(.58f, edge * .075f + cellSeed[a] * .08f);
                    break;
                }
                default:
                    cellDelay[a] = 0;
                    break;
            }
        }
        // Один пакетный getPixels вместо тысяч JNI-вызовов getPixel на UI-потоке
        ensureBuildPixels();
        try {
            if (effect == PengramConfig.DELETE_EFFECT_PUZZLE) {
                buildPuzzle();
            } else if (effect == PengramConfig.DELETE_EFFECT_SHARDS) {
                buildShards();
            } else if (effect == PengramConfig.DELETE_EFFECT_VOXELS) {
                buildVoxels();
            } else if (effect == PengramConfig.DELETE_EFFECT_PORTAL_GUN) {
                buildPortalGun();
            } else if (effect == PengramConfig.DELETE_EFFECT_VORONOI) {
                buildVoronoi();
            }
        } finally {
            buildPixels = null;
        }
        // Аппаратный слой здесь вреден: содержимое меняется каждый кадр, и слой
        // приходится целиком перерисовывать в отдельную текстуру — это и давало
        // рывки на предпросмотре. Рисуем напрямую.
        setLayerType(LAYER_TYPE_NONE, null);
    }

    /**
     * Режем снимок на крупные куски с замками «выступ — впадина».
     * Пути строятся один раз: в кадре никаких новых объектов не появляется.
     */
    private void buildPuzzle() {
        if (bmpW <= 0 || bmpH <= 0) {
            return;
        }
        pieceCols = Math.max(3, Math.min(6, Math.round(bmpW / (float) AndroidUtilities.dp(72))));
        pieceRows = Math.max(2, Math.min(5, Math.round(bmpH / (float) AndroidUtilities.dp(54))));
        final int count = pieceCols * pieceRows;
        piecePaths = new android.graphics.Path[count];
        pieceX = new float[count];
        pieceY = new float[count];
        pieceCx = new float[count];
        pieceCy = new float[count];
        pieceDelay = new float[count];
        pieceVx = new float[count];
        pieceVy = new float[count];
        pieceSpin = new float[count];

        final float pw = bmpW / (float) pieceCols;
        final float ph = bmpH / (float) pieceRows;
        final float knob = Math.min(pw, ph) * 0.17f;
        final int startCol = random.nextInt(pieceCols);
        final int startRow = random.nextInt(pieceRows);
        final float maxDistance = (float) Math.hypot(pieceCols, pieceRows);
        final RectF rect = new RectF();
        final android.graphics.Path bump = new android.graphics.Path();

        for (int a = 0; a < count; ++a) {
            final int col = a % pieceCols;
            final int row = a / pieceCols;
            final float left = col * pw;
            final float top = row * ph;
            pieceX[a] = left;
            pieceY[a] = top;
            pieceCx[a] = left + pw / 2f;
            pieceCy[a] = top + ph / 2f;

            if (isPieceEmpty(left, top, pw, ph)) {
                piecePaths[a] = null;   // прозрачные места кусков не дают
                continue;
            }

            final android.graphics.Path path = new android.graphics.Path();
            rect.set(left, top, left + pw, top + ph);
            path.addRoundRect(rect, knob * 0.35f, knob * 0.35f, android.graphics.Path.Direction.CW);

            // правое ребро
            if (col < pieceCols - 1) {
                bump.reset();
                bump.addCircle(left + pw, top + ph / 2f, knob, android.graphics.Path.Direction.CW);
                path.op(bump, ((col + row) % 2 == 0)
                        ? android.graphics.Path.Op.UNION : android.graphics.Path.Op.DIFFERENCE);
            }
            // левое ребро — зеркально соседу
            if (col > 0) {
                bump.reset();
                bump.addCircle(left, top + ph / 2f, knob, android.graphics.Path.Direction.CW);
                path.op(bump, ((col - 1 + row) % 2 == 0)
                        ? android.graphics.Path.Op.DIFFERENCE : android.graphics.Path.Op.UNION);
            }
            // нижнее ребро
            if (row < pieceRows - 1) {
                bump.reset();
                bump.addCircle(left + pw / 2f, top + ph, knob, android.graphics.Path.Direction.CW);
                path.op(bump, ((col + row) % 2 == 0)
                        ? android.graphics.Path.Op.DIFFERENCE : android.graphics.Path.Op.UNION);
            }
            // верхнее ребро
            if (row > 0) {
                bump.reset();
                bump.addCircle(left + pw / 2f, top, knob, android.graphics.Path.Direction.CW);
                path.op(bump, ((col + row - 1) % 2 == 0)
                        ? android.graphics.Path.Op.UNION : android.graphics.Path.Op.DIFFERENCE);
            }
            piecePaths[a] = path;

            final float distance = (float) Math.hypot(col - startCol, row - startRow);
            pieceDelay[a] = Math.min(0.5f, distance / Math.max(1f, maxDistance) * 0.5f);
            final float dirX = (col + 0.5f) / pieceCols - 0.5f;
            pieceVx[a] = dirX * AndroidUtilities.dp(70) + (random.nextFloat() - 0.5f) * AndroidUtilities.dp(16);
            pieceVy[a] = AndroidUtilities.dp(26) + random.nextFloat() * AndroidUtilities.dp(18);
            pieceSpin[a] = (random.nextFloat() - 0.5f) * 50f;
        }
    }

    /**
     * «Осколки»: сетка режется по диагоналям на треугольники, вершины немного
     * сдвинуты — получается рваная мозаика, а не аккуратная шахматка.
     * Как и у пазла, все пути строятся один раз.
     */
    private void buildShards() {
        if (bmpW <= 0 || bmpH <= 0) {
            return;
        }
        pieceCols = Math.max(3, Math.min(7, Math.round(bmpW / (float) AndroidUtilities.dp(56))));
        pieceRows = Math.max(2, Math.min(6, Math.round(bmpH / (float) AndroidUtilities.dp(44))));
        final int cells = pieceCols * pieceRows;
        final int count = cells * 2;
        piecePaths = new android.graphics.Path[count];
        pieceX = new float[count];
        pieceY = new float[count];
        pieceCx = new float[count];
        pieceCy = new float[count];
        pieceDelay = new float[count];
        pieceVx = new float[count];
        pieceVy = new float[count];
        pieceSpin = new float[count];

        final float pw = bmpW / (float) pieceCols;
        final float ph = bmpH / (float) pieceRows;
        final float jitter = Math.min(pw, ph) * 0.18f;
        final float centerX = bmpW / 2f;
        final float centerY = bmpH / 2f;

        for (int cell = 0; cell < cells; ++cell) {
            final int col = cell % pieceCols;
            final int row = cell / pieceCols;
            final float left = col * pw;
            final float top = row * ph;
            final boolean flip = ((col + row) % 2) == 0;

            if (isPieceEmpty(left, top, pw, ph)) {
                continue;   // прозрачный участок осколков не даёт
            }

            // углы ячейки с лёгким смещением — сколы выглядят неровными
            final float jx = (random.nextFloat() - 0.5f) * jitter;
            final float jy = (random.nextFloat() - 0.5f) * jitter;
            final float x0 = left, y0 = top;
            final float x1 = left + pw, y1 = top;
            final float x2 = left + pw, y2 = top + ph;
            final float x3 = left, y3 = top + ph;
            final float mx = left + pw / 2f + jx;
            final float my = top + ph / 2f + jy;

            for (int half = 0; half < 2; ++half) {
                final int a = cell * 2 + half;
                final android.graphics.Path path = new android.graphics.Path();
                final float ax, ay, bx, by;
                if (flip == (half == 0)) {
                    ax = x0; ay = y0; bx = x1; by = y1;
                } else {
                    ax = x2; ay = y2; bx = x3; by = y3;
                }
                final float cx2 = half == 0 ? x2 : x0;
                final float cy2 = half == 0 ? y2 : y0;
                path.moveTo(ax, ay);
                path.lineTo(bx, by);
                path.lineTo(mx, my);
                path.lineTo(cx2, cy2);
                path.close();
                piecePaths[a] = path;

                pieceX[a] = left;
                pieceY[a] = top;
                pieceCx[a] = (ax + bx + mx + cx2) / 4f;
                pieceCy[a] = (ay + by + my + cy2) / 4f;
                pieceDelay[a] = random.nextFloat() * 0.1f;

                final float dirX = (pieceCx[a] - centerX) / Math.max(1f, bmpW / 2f);
                final float dirY = (pieceCy[a] - centerY) / Math.max(1f, bmpH / 2f);
                pieceVx[a] = dirX * AndroidUtilities.dp(90) * (0.7f + random.nextFloat() * 0.6f);
                pieceVy[a] = dirY * AndroidUtilities.dp(45) - AndroidUtilities.dp(20) * random.nextFloat();
                pieceSpin[a] = (random.nextFloat() - 0.5f) * 220f;
            }
        }
    }

    // ------------------------------------------------- подготовка новых эффектов

    /**
     * Minecraft: сообщение — это блок, который выбивают киркой.
     * Режем снимок на ровные кубики и заранее раскидываем пиксельные частицы,
     * цвет которых берём прямо из снимка — осколки «того же материала».
     */
    private void buildVoxels() {
        if (bmpW <= 0 || bmpH <= 0) {
            return;
        }
        voxelSize = AndroidUtilities.dpf2(9f);
        voxelCols = Math.max(1, (int) Math.ceil(bmpW / voxelSize));
        voxelRows = Math.max(1, (int) Math.ceil(bmpH / voxelSize));
        final int count = voxelCols * voxelRows;
        voxelOn = new boolean[count];
        voxelVx = new float[count];
        voxelVy = new float[count];
        voxelDelay = new float[count];
        voxelSeed = new float[count];
        final float centerX = bmpW / 2f;
        final float spread = AndroidUtilities.dpf2(62f);
        for (int a = 0; a < count; ++a) {
            final int col = a % voxelCols;
            final int row = a / voxelCols;
            final float left = col * voxelSize;
            final float top = row * voxelSize;
            if (isPieceEmpty(left, top, voxelSize, voxelSize)) {
                continue;
            }
            voxelOn[a] = true;
            voxelSeed[a] = random.nextFloat();
            final float dir = (left + voxelSize / 2f - centerX) / Math.max(1f, centerX);
            voxelVx[a] = dir * spread * (0.6f + random.nextFloat() * 0.9f)
                    + (random.nextFloat() - 0.5f) * AndroidUtilities.dpf2(26f);
            // блоки сначала подпрыгивают, потом их забирает гравитация
            voxelVy[a] = -AndroidUtilities.dpf2(34f) * (0.5f + random.nextFloat());
            voxelDelay[a] = Math.min(0.42f, (1f - row / (float) voxelRows) * 0.22f + voxelSeed[a] * 0.2f);
        }

        final int parts = Math.max(24, Math.min(110, count / 3));
        partX = new float[parts];
        partY = new float[parts];
        partVx = new float[parts];
        partVy = new float[parts];
        partSize = new float[parts];
        partDelay = new float[parts];
        partColor = new int[parts];
        for (int a = 0; a < parts; ++a) {
            int px = 0, py = 0, color = 0;
            for (int tries = 0; tries < 8; ++tries) {
                px = random.nextInt(Math.max(1, bmpW));
                py = random.nextInt(Math.max(1, bmpH));
                color = samplePixelFast(px, py);
                if (Color.alpha(color) > 40) {
                    break;
                }
            }
            if (Color.alpha(color) <= 40) {
                color = 0xFF8C8C8C;
            }
            partX[a] = px;
            partY[a] = py;
            partColor[a] = 0xFF000000 | color;
            partSize[a] = AndroidUtilities.dpf2(1.5f) * (1f + random.nextFloat() * 1.6f);
            final double angle = random.nextFloat() * Math.PI * 2;
            final float speed = AndroidUtilities.dpf2(40f) * (0.4f + random.nextFloat());
            partVx[a] = (float) Math.cos(angle) * speed;
            partVy[a] = (float) Math.sin(angle) * speed - AndroidUtilities.dpf2(46f) * random.nextFloat();
            partDelay[a] = random.nextFloat() * 0.3f;
        }
    }

    /** геометрия двух порталов и искры, которые засасывает в оранжевый */
    private void buildPortalGun() {
        portalArx = Math.max(AndroidUtilities.dpf2(40f), bmpW * 0.34f);
        portalAry = Math.max(AndroidUtilities.dpf2(7f), portalArx * 0.21f);
        portalAx = bmpW * 0.34f;
        portalAy = bmpH + AndroidUtilities.dpf2(5f);

        portalBrx = portalArx * 0.82f;
        portalBry = portalAry * 0.82f;
        portalBx = bmpW * 0.74f;
        portalBy = -AndroidUtilities.dpf2(22f);

        final int count = 26;
        sparkAngle = new float[count];
        sparkRadius = new float[count];
        sparkSpeed = new float[count];
        sparkSize = new float[count];
        for (int a = 0; a < count; ++a) {
            sparkAngle[a] = random.nextFloat() * 360f;
            sparkRadius[a] = 0.45f + random.nextFloat() * 0.95f;
            sparkSpeed[a] = (random.nextFloat() < 0.5f ? -1f : 1f) * (160f + random.nextFloat() * 340f);
            sparkSize[a] = AndroidUtilities.dpf2(1f) * (1f + random.nextFloat() * 1.8f);
        }
    }

    /**
     * Стекло: диаграмма Вороного по случайным центрам.
     * Каждая ячейка получается отсечением прямоугольника серединными перпендикулярами
     * (алгоритм Сазерленда — Ходжмана) — честные выпуклые осколки без единой лишней грани.
     */
    private void buildVoronoi() {
        if (bmpW <= 0 || bmpH <= 0) {
            return;
        }
        final int count = Math.max(12, Math.min(22,
                Math.round(bmpW * bmpH / (float) (AndroidUtilities.dp(38) * AndroidUtilities.dp(38)))));
        final float[] seedX = new float[count];
        final float[] seedY = new float[count];
        final float minDist = (float) Math.sqrt(bmpW * (double) bmpH / count) * 0.55f;
        for (int a = 0; a < count; ++a) {
            float bestX = 0, bestY = 0, bestScore = -1f;
            for (int tries = 0; tries < 10; ++tries) {
                final float x = random.nextFloat() * bmpW;
                final float y = random.nextFloat() * bmpH;
                float nearest = Float.MAX_VALUE;
                for (int b = 0; b < a; ++b) {
                    nearest = Math.min(nearest, (float) Math.hypot(x - seedX[b], y - seedY[b]));
                }
                if (nearest > bestScore) {
                    bestScore = nearest;
                    bestX = x;
                    bestY = y;
                }
                if (nearest > minDist) {
                    break;
                }
            }
            seedX[a] = bestX;
            seedY[a] = bestY;
        }

        piecePaths = new android.graphics.Path[count];
        pieceX = new float[count];
        pieceY = new float[count];
        pieceCx = new float[count];
        pieceCy = new float[count];
        pieceDelay = new float[count];
        pieceVx = new float[count];
        pieceVy = new float[count];
        pieceSpin = new float[count];
        pieceW = new float[count];
        pieceH = new float[count];
        pieceFlip = new float[count];
        pieceCols = 1;
        pieceRows = 1;
        crackPath = new android.graphics.Path();

        // точка удара: от неё расходятся трещины и считается очередь разлёта
        final float hitX = bmpW * (0.3f + random.nextFloat() * 0.4f);
        final float hitY = bmpH * (0.3f + random.nextFloat() * 0.4f);
        final float maxDist = (float) Math.hypot(bmpW, bmpH);

        float[] polyX = new float[32];
        float[] polyY = new float[32];
        final float[] bufX = new float[32];
        final float[] bufY = new float[32];

        for (int a = 0; a < count; ++a) {
            int n = 4;
            polyX[0] = 0; polyY[0] = 0;
            polyX[1] = bmpW; polyY[1] = 0;
            polyX[2] = bmpW; polyY[2] = bmpH;
            polyX[3] = 0; polyY[3] = bmpH;

            for (int b = 0; b < count && n >= 3; ++b) {
                if (b == a) {
                    continue;
                }
                // полуплоскость «ближе к a, чем к b»
                final float nx = seedX[b] - seedX[a];
                final float ny = seedY[b] - seedY[a];
                final float mx = (seedX[a] + seedX[b]) / 2f;
                final float my = (seedY[a] + seedY[b]) / 2f;
                if (Math.abs(nx) < 0.0001f && Math.abs(ny) < 0.0001f) {
                    continue;
                }
                int out = 0;
                for (int i = 0; i < n; ++i) {
                    final int j = (i + 1) % n;
                    final float di = (polyX[i] - mx) * nx + (polyY[i] - my) * ny;
                    final float dj = (polyX[j] - mx) * nx + (polyY[j] - my) * ny;
                    if (di <= 0 && out < bufX.length) {
                        bufX[out] = polyX[i];
                        bufY[out] = polyY[i];
                        ++out;
                    }
                    if ((di < 0 && dj > 0) || (di > 0 && dj < 0)) {
                        final float k = di / (di - dj);
                        if (out < bufX.length) {
                            bufX[out] = polyX[i] + (polyX[j] - polyX[i]) * k;
                            bufY[out] = polyY[i] + (polyY[j] - polyY[i]) * k;
                            ++out;
                        }
                    }
                }
                n = out;
                System.arraycopy(bufX, 0, polyX, 0, n);
                System.arraycopy(bufY, 0, polyY, 0, n);
            }
            if (n < 3) {
                continue;
            }

            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            float cx = 0, cy = 0;
            for (int i = 0; i < n; ++i) {
                minX = Math.min(minX, polyX[i]);
                maxX = Math.max(maxX, polyX[i]);
                minY = Math.min(minY, polyY[i]);
                maxY = Math.max(maxY, polyY[i]);
                cx += polyX[i];
                cy += polyY[i];
            }
            cx /= n;
            cy /= n;
            if (isPieceEmpty(minX, minY, maxX - minX, maxY - minY)) {
                continue;   // прозрачный участок осколка не даёт
            }

            final android.graphics.Path path = new android.graphics.Path();
            path.moveTo(polyX[0], polyY[0]);
            for (int i = 1; i < n; ++i) {
                path.lineTo(polyX[i], polyY[i]);
            }
            path.close();
            piecePaths[a] = path;
            crackPath.addPath(path);

            pieceX[a] = minX;
            pieceY[a] = minY;
            pieceW[a] = maxX - minX;
            pieceH[a] = maxY - minY;
            pieceCx[a] = cx;
            pieceCy[a] = cy;

            final float dist = (float) Math.hypot(cx - hitX, cy - hitY) / Math.max(1f, maxDist);
            pieceDelay[a] = Math.min(0.5f, dist * 0.45f + random.nextFloat() * 0.06f);
            final float dirX = (cx - hitX) / Math.max(1f, bmpW / 2f);
            final float dirY = (cy - hitY) / Math.max(1f, bmpH / 2f);
            pieceVx[a] = dirX * AndroidUtilities.dpf2(85f) * (0.7f + random.nextFloat() * 0.7f);
            pieceVy[a] = dirY * AndroidUtilities.dpf2(48f) - AndroidUtilities.dpf2(26f) * random.nextFloat();
            pieceSpin[a] = (random.nextFloat() - 0.5f) * 260f;
            pieceFlip[a] = (0.6f + random.nextFloat() * 1.8f) * (random.nextFloat() < 0.5f ? -1f : 1f);
        }
    }

    private int[] buildPixels;
    private boolean selfLocationCached;

    private void ensureBuildPixels() {
        if (bitmap == null || bitmap.isRecycled() || bmpW <= 0 || bmpH <= 0) {
            buildPixels = null;
            return;
        }
        if (effect == PengramConfig.DELETE_EFFECT_PUZZLE
                || effect == PengramConfig.DELETE_EFFECT_SHARDS
                || effect == PengramConfig.DELETE_EFFECT_VOXELS
                || effect == PengramConfig.DELETE_EFFECT_VORONOI) {
            try {
                buildPixels = new int[bmpW * bmpH];
                bitmap.getPixels(buildPixels, 0, bmpW, 0, 0, bmpW, bmpH);
            } catch (Throwable e) {
                buildPixels = null;
            }
        }
    }

    private int samplePixelFast(int px, int py) {
        if (px < 0 || py < 0 || px >= bmpW || py >= bmpH) {
            return 0;
        }
        final int[] buf = buildPixels;
        if (buf != null) {
            final int idx = py * bmpW + px;
            if (idx >= 0 && idx < buf.length) {
                return buf[idx];
            }
        }
        try {
            return bitmap.getPixel(px, py);
        } catch (Throwable e) {
            return 0;
        }
    }

    /** кусок целиком прозрачный? тогда он не нужен */
    private boolean isPieceEmpty(float left, float top, float pw, float ph) {
        try {
            for (int x = 0; x < 5; ++x) {
                for (int y = 0; y < 5; ++y) {
                    final int px = (int) Math.min(bmpW - 1, left + pw * (x + 0.5f) / 5f);
                    final int py = (int) Math.min(bmpH - 1, top + ph * (y + 0.5f) / 5f);
                    if (px < 0 || py < 0) {
                        continue;
                    }
                    if ((samplePixelFast(px, py) >>> 24) > 8) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** сколько длится эффект — нужно вызывающему, чтобы не гадать с задержками */
    public static long durationFor(int effect) {
        return effect == PengramConfig.DELETE_EFFECT_NONE ? 0 : durationOf(effect);
    }

    /** убрать уже идущие эффекты из контейнера: быстрые повторные запуски не должны накладываться */
    public static void cancelAll(ViewGroup container) {
        if (container == null) {
            return;
        }
        for (int a = container.getChildCount() - 1; a >= 0; --a) {
            final View child = container.getChildAt(a);
            if (child instanceof PengramDeleteEffectView) {
                ((PengramDeleteEffectView) child).finish();
            }
        }
    }

    private static long durationOf(int effect) {
        switch (effect) {
            case PengramConfig.DELETE_EFFECT_BURN: return 900;
            case PengramConfig.DELETE_EFFECT_SHATTER: return 850;
            case PengramConfig.DELETE_EFFECT_COLLAPSE: return 520;
            case PengramConfig.DELETE_EFFECT_SLIDE: return 480;
            case PengramConfig.DELETE_EFFECT_IMPLODE: return 620;
            case PengramConfig.DELETE_EFFECT_PIXELATE: return 700;
            case PengramConfig.DELETE_EFFECT_PUZZLE: return 950;
            case PengramConfig.DELETE_EFFECT_SHARDS: return 900;
            case PengramConfig.DELETE_EFFECT_TNT: return 1050;
            case PengramConfig.DELETE_EFFECT_PORTAL: return 1000;
            case PengramConfig.DELETE_EFFECT_PORTAL_BLOCKS: return 1250;
            case PengramConfig.DELETE_EFFECT_GHOST: return 920;
            case PengramConfig.DELETE_EFFECT_GLITCH: return 700;
            case PengramConfig.DELETE_EFFECT_SWEEP: return 760;
            case PengramConfig.DELETE_EFFECT_VOXELS: return 1150;
            case PengramConfig.DELETE_EFFECT_PORTAL_GUN: return 1400;
            case PengramConfig.DELETE_EFFECT_VORONOI: return 1050;
            default: return 800;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopFollowing();
        if (!finished) {
            finished = true;
        }
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    public void start(Runnable whenDone) {
        this.whenDone = whenDone;
        startTime = android.os.SystemClock.elapsedRealtime();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bitmap == null || bitmap.isRecycled()) {
            finish();
            return;
        }
        if (startTime == 0) {
            startTime = android.os.SystemClock.elapsedRealtime();
        }
        final long passed = android.os.SystemClock.elapsedRealtime() - startTime - startDelay;
        syncGeometry();
        if (passed < 0) {
            // очередь ещё не дошла до этого сообщения — держим его нетронутым
            canvas.save();
            if (hasBounds) {
                canvas.clipRect(bounds);
            }
            canvas.drawBitmap(bitmap, originX, originY, paint);
            canvas.restore();
            postInvalidateOnAnimation();
            return;
        }
        final float t = Math.min(1f, passed / (float) duration);

        canvas.save();
        if (hasBounds) {
            canvas.clipRect(bounds);
        }
        canvas.translate(originX, originY);

        switch (effect) {
            case PengramConfig.DELETE_EFFECT_COLLAPSE: drawCollapse(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_SLIDE: drawSlide(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_IMPLODE: drawImplode(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_PUZZLE: drawPuzzle(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_SHARDS: drawShards(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_GHOST: drawGhost(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_GLITCH: drawGlitch(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_SWEEP: drawSweep(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_VOXELS: drawVoxels(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_PORTAL_GUN: drawPortalGun(canvas, t); break;
            case PengramConfig.DELETE_EFFECT_VORONOI: drawVoronoi(canvas, t); break;
            default: drawCells(canvas, t); break;
        }

        canvas.restore();

        if (t >= 1f) {
            finish();
        } else {
            postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------- цельные эффекты

    private void drawCollapse(Canvas canvas, float t) {
        final float e = CubicBezierInterpolator.EASE_IN.getInterpolation(t);
        canvas.save();
        canvas.translate(bmpW / 2f, bmpH);
        canvas.scale(1f - 0.25f * e, Math.max(0.001f, 1f - e), 0, 0);
        canvas.translate(-bmpW / 2f, -bmpH);
        paint.setAlpha((int) (255 * (1f - t * t)));
        canvas.drawBitmap(bitmap, 0, 0, paint);
        canvas.restore();
    }

    private void drawSlide(Canvas canvas, float t) {
        final float e = CubicBezierInterpolator.EASE_IN.getInterpolation(t);
        canvas.save();
        canvas.translate(bmpW * e * 0.55f, 0);
        canvas.rotate(6f * e, bmpW / 2f, bmpH / 2f);
        paint.setAlpha((int) (255 * (1f - e)));
        canvas.drawBitmap(bitmap, 0, 0, paint);
        canvas.restore();
    }

    private void drawImplode(Canvas canvas, float t) {
        final float e = CubicBezierInterpolator.EASE_IN.getInterpolation(t);
        canvas.save();
        canvas.rotate(28f * e, bmpW / 2f, bmpH / 2f);
        canvas.scale(Math.max(0.001f, 1f - e), Math.max(0.001f, 1f - e), bmpW / 2f, bmpH / 2f);
        paint.setAlpha((int) (255 * (1f - e * e)));
        canvas.drawBitmap(bitmap, 0, 0, paint);
        canvas.restore();
    }

    /** каскад кусочков пазла: импульс наружу-вниз, лёгкое вращение и падение */
    private void drawPuzzle(Canvas canvas, float t) {
        if (piecePaths == null) {
            drawCells(canvas, t);
            return;
        }
        for (int a = 0; a < piecePaths.length; ++a) {
            final android.graphics.Path path = piecePaths[a];
            if (path == null) {
                continue;
            }
            final float delay = pieceDelay[a];
            final float local = delay >= 1f ? 0f : Math.max(0f, Math.min(1f, (t - delay) / (1f - delay)));
            float alpha = local >= 0.7f ? 1f - (local - 0.7f) / 0.3f : 1f;
            if (alpha <= 0.01f) {
                continue;
            }
            final float dx = pieceVx[a] * local;
            final float dy = pieceVy[a] * local + AndroidUtilities.dp(130) * local * local;
            alpha *= edgeFade(pieceX[a] + dx, pieceY[a] + dy, bmpW / (float) pieceCols, bmpH / (float) pieceRows);
            if (alpha <= 0.01f) {
                continue;
            }
            canvas.save();
            canvas.translate(dx, dy);
            canvas.rotate(pieceSpin[a] * local, pieceCx[a], pieceCy[a]);
            canvas.clipPath(path);
            paint.setAlpha((int) (255 * alpha));
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
        }
    }

    /** осколки: разлёт от центра, вращение и гравитация */
    private void drawShards(Canvas canvas, float t) {
        if (piecePaths == null) {
            drawCells(canvas, t);
            return;
        }
        final float gravity = AndroidUtilities.dp(90);
        for (int a = 0; a < piecePaths.length; ++a) {
            final android.graphics.Path path = piecePaths[a];
            if (path == null) {
                continue;
            }
            final float delay = pieceDelay[a];
            final float local = delay >= 1f ? 0f : clamp01((t - delay) / (1f - delay));
            if (local <= 0f) {
                continue;
            }
            float alpha = local >= 0.72f ? 1f - (local - 0.72f) / 0.28f : 1f;
            if (alpha <= 0.01f) {
                continue;
            }
            final float dx = pieceVx[a] * local;
            final float dy = pieceVy[a] * local + gravity * local * local;
            alpha *= edgeFade(pieceX[a] + dx, pieceY[a] + dy, bmpW / (float) pieceCols, bmpH / (float) pieceRows);
            if (alpha <= 0.01f) {
                continue;
            }
            canvas.save();
            canvas.translate(dx, dy);
            canvas.rotate(pieceSpin[a] * local, pieceCx[a], pieceCy[a]);
            canvas.clipPath(path);
            paint.setAlpha((int) (255 * alpha));
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
        }
    }

    /** призрак: копия сообщения всплывает, покачиваясь, и тает */
    private void drawGhost(Canvas canvas, float t) {
        final float e = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
        final float lift = -bmpH * 0.85f * e;
        final float sway = (float) Math.sin(t * 6.5f) * AndroidUtilities.dp(7) * (0.25f + e);
        canvas.save();
        canvas.translate(sway, lift);
        canvas.scale(1f + 0.05f * e, 1f + 0.1f * e, bmpW / 2f, bmpH);
        canvas.skew((float) Math.sin(t * 5.2f) * 0.05f * (0.3f + e), 0);
        paint.setAlpha((int) (255 * (1f - e) * (1f - 0.25f * t)));
        canvas.drawBitmap(bitmap, 0, 0, paint);
        canvas.restore();
    }

    /** помехи: сообщение рвётся на полосы с цветным развалом */
    private void drawGlitch(Canvas canvas, float t) {
        final int bands = GRID_Y + 3;
        final float bh = bmpH / (float) bands;
        final float srcBh = bitmap.getHeight() / (float) bands;
        final float split = AndroidUtilities.dp(3);
        for (int i = 0; i < bands; ++i) {
            final float seed = cellSeed[(i * GRID_X + i) % cellSeed.length];
            float shift = (float) Math.sin(t * 24f + i * 1.7f) * AndroidUtilities.dp(13) * (0.25f + t) * (0.4f + seed);
            if ((((int) (t * 16f)) + i) % 5 == 0) {
                shift *= 1.8f;   // редкие сильные срывы строки
            }
            float alpha = clamp01(1f - (t - seed * 0.22f) / 0.78f);
            if (alpha <= 0.01f) {
                continue;
            }
            final float top = i * bh;
            alpha *= edgeFade(shift, top, bmpW, bh);
            if (alpha <= 0.01f) {
                continue;
            }
            src.set(0, (int) (i * srcBh), bitmap.getWidth(), (int) Math.ceil((i + 1) * srcBh));
            dst.set(shift, top, bmpW + shift, top + bh);

            paint.setAlpha((int) (110 * alpha));
            paint.setColorFilter(glitchRed);
            dst.offset(-split, 0);
            canvas.drawBitmap(bitmap, src, dst, paint);
            paint.setColorFilter(glitchCyan);
            dst.offset(split * 2f, 0);
            canvas.drawBitmap(bitmap, src, dst, paint);

            paint.setColorFilter(null);
            paint.setAlpha((int) (255 * alpha));
            dst.offset(-split, 0);
            canvas.drawBitmap(bitmap, src, dst, paint);
        }
        paint.setColorFilter(null);
    }

    /** шторка: светящаяся кромка идёт слева направо и стирает пузырь */
    private void drawSweep(Canvas canvas, float t) {
        final float e = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
        final float edge = bmpW * e * 1.08f;
        if (edge < bmpW) {
            canvas.save();
            canvas.clipRect(edge, 0, bmpW, bmpH);
            paint.setAlpha((int) (255 * (1f - 0.35f * t)));
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();

            final float band = AndroidUtilities.dp(26);
            sweepMatrix.setTranslate(edge - band, 0);
            sweepShader.setLocalMatrix(sweepMatrix);
            glow.setShader(sweepShader);
            glow.setAlpha((int) (255 * clamp01(1.15f - t)));
            canvas.drawRect(edge - band, 0, edge + AndroidUtilities.dp(2), bmpH, glow);
            glow.setShader(null);
            glow.setAlpha(255);
        }
    }

    /** динамит: вспышка в центре и расходящаяся ударная волна */
    private void drawBlast(Canvas canvas, float t) {
        final float cx = bmpW / 2f;
        final float cy = bmpH / 2f;
        glow.setShader(null);
        if (t < 0.24f) {
            final float f = 1f - t / 0.24f;
            glow.setStyle(Paint.Style.FILL);
            glow.setColor(0xFFFFF4D6);
            glow.setAlpha((int) (225 * f));
            canvas.drawCircle(cx, cy, AndroidUtilities.dp(22) + (1f - f) * AndroidUtilities.dp(64), glow);
        }
        final float ring = clamp01(1f - t * 1.35f);
        if (ring > 0.01f) {
            final float radius = AndroidUtilities.dp(16) + t * Math.max(bmpW, bmpH) * 0.95f;
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(AndroidUtilities.dp(5) * ring + AndroidUtilities.dp(1));
            glow.setColor(0xFFFFB457);
            glow.setAlpha((int) (210 * ring));
            canvas.drawCircle(cx, cy, radius, glow);
            glow.setStyle(Paint.Style.FILL);
        }
        glow.setAlpha(255);
    }

    // ------------------------------------------------------- клеточные эффекты

    private void drawCells(Canvas canvas, float t) {
        if (effect == PengramConfig.DELETE_EFFECT_TNT && t < .46f) {
            // Взведение в стиле блочного TNT: белые вспышки всё чаще и короткое «раздувание».
            final float armed = t / .46f;
            final float pulse = (float) Math.pow(Math.max(0f, Math.sin((3f + armed * 5f) * Math.PI * armed)), 1.7);
            final float swell = 1f + pulse * .035f;
            canvas.save();
            canvas.scale(swell, swell, bmpW / 2f, bmpH / 2f);
            paint.setAlpha(255);
            paint.setColorFilter(null);
            canvas.drawBitmap(bitmap, 0, 0, paint);
            glow.setStyle(Paint.Style.FILL);
            glow.setColor(Color.WHITE);
            glow.setAlpha((int) ((45 + 180 * armed) * pulse));
            canvas.drawRoundRect(0, 0, bmpW, bmpH, AndroidUtilities.dp(8), AndroidUtilities.dp(8), glow);
            canvas.restore();
            glow.setAlpha(255);
            return;
        }
        if (effect == PengramConfig.DELETE_EFFECT_TNT) t = (t - .46f) / .54f;
        if (effect == PengramConfig.DELETE_EFFECT_PORTAL_BLOCKS) drawPortalBlocks(canvas, t);

        final float w = bmpW / (float) GRID_X;
        final float h = bmpH / (float) GRID_Y;
        final float bw = bitmap.getWidth() / (float) GRID_X;
        final float bh = bitmap.getHeight() / (float) GRID_Y;

        for (int a = 0; a < GRID_X * GRID_Y; ++a) {
            final int cx = a % GRID_X;
            final int cy = a / GRID_X;
            final float local = cellDelay[a] >= 1f ? 0f
                    : Math.max(0f, Math.min(1f, (t - cellDelay[a]) / (1f - cellDelay[a])));
            if (local >= 1f) {
                continue;
            }
            src.set((int) (cx * bw), (int) (cy * bh), (int) Math.ceil((cx + 1) * bw), (int) Math.ceil((cy + 1) * bh));
            float x = cx * w;
            float y = cy * h;
            float scale = 1f;
            float rotate = 0f;
            float alpha = 1f;

            switch (effect) {
                case PengramConfig.DELETE_EFFECT_DUST: {
                    final float e = local * local;
                    x += e * dp34 * cellSpeed[a];
                    y -= e * dp18 * (0.3f + cellSeed[a]);
                    scale = 1f - 0.45f * e;
                    alpha = 1f - local;
                    break;
                }
                case PengramConfig.DELETE_EFFECT_BURN: {
                    final float e = local;
                    y -= e * dp34 * (0.4f + cellSeed[a]);
                    x += (cellAngle[a]) * dp16 * e;
                    scale = 1f - 0.5f * e;
                    alpha = 1f - e;
                    break;
                }
                case PengramConfig.DELETE_EFFECT_SHATTER: {
                    final float e = local * local;
                    final float dirX = (cx + 0.5f) / GRID_X - 0.5f;
                    final float dirY = (cy + 0.5f) / GRID_Y - 0.5f;
                    x += dirX * dp90 * e * cellSpeed[a];
                    y += (dirY * dp70 + dp60 * e) * e * cellSpeed[a];
                    rotate = cellAngle[a] * 90f * e;
                    alpha = 1f - e;
                    break;
                }
                case PengramConfig.DELETE_EFFECT_TNT: {
                    final float e = local;
                    final float dirX = (cx + 0.5f) / GRID_X - 0.5f;
                    final float dirY = (cy + 0.5f) / GRID_Y - 0.5f;
                    // ближе к эпицентру — сильнее импульс
                    final float push = 0.22f / ((float) Math.hypot(dirX, dirY) + 0.1f) * cellSpeed[a];
                    x += dirX * dp110 * push * e;
                    y += dirY * dp80 * push * e + dp70 * e * e;
                    rotate = cellAngle[a] * 70f * e;
                    scale = 1f - 0.3f * e;
                    alpha = 1f - e * e;
                    break;
                }
                case PengramConfig.DELETE_EFFECT_PORTAL: {
                    final float e = CubicBezierInterpolator.EASE_IN.getInterpolation(local);
                    final float centerX = bmpW / 2f;
                    final float centerY = bmpH / 2f;
                    final float px = x + w / 2f - centerX;
                    final float py = y + h / 2f - centerY;
                    final float radius = (float) Math.hypot(px, py) * (1f - e);
                    final float angle = (float) Math.atan2(py, px) + 4.4f * e * (0.6f + cellSeed[a] * 0.6f);
                    x = centerX + (float) Math.cos(angle) * radius - w / 2f;
                    y = centerY + (float) Math.sin(angle) * radius - h / 2f;
                    scale = 1f - 0.8f * e;
                    rotate = angle * 12f;
                    alpha = 1f - e * e;
                    break;
                }
                case PengramConfig.DELETE_EFFECT_PORTAL_BLOCKS: {
                    // Кусок не летит к рамке: пиксели сообщения прямо на месте заменяются порталом.
                    scale = 1f;
                    rotate = 0f;
                    alpha = local < .88f ? 1f : clamp01((1f - local) / .12f);
                    break;
                }
                case PengramConfig.DELETE_EFFECT_DISSOLVE: {
                    scale = 1f - 0.2f * local;
                    alpha = 1f - local;
                    y -= local * dp6;
                    break;
                }
                case PengramConfig.DELETE_EFFECT_PIXELATE: {
                    final float grow = 1f + local * 1.6f;
                    scale = grow;
                    alpha = 1f - local * local;
                    break;
                }
                default: {
                    alpha = 1f - local;
                    break;
                }
            }

            alpha *= edgeFade(x, y, w, h);
            if (alpha <= 0.01f) {
                continue;
            }
            dst.set(x, y, x + w, y + h);
            // save/restore стоят дорого, а большинству клеток они не нужны вовсе
            final boolean transformed = rotate != 0 || scale != 1f;
            if (transformed) {
                canvas.save();
                canvas.rotate(rotate, dst.centerX(), dst.centerY());
                canvas.scale(scale, scale, dst.centerX(), dst.centerY());
            }
            paint.setAlpha((int) (255 * Math.max(0f, Math.min(1f, alpha))));
            if (effect == PengramConfig.DELETE_EFFECT_PORTAL_BLOCKS && local > .18f) {
                // Сначала виден исходный фрагмент, затем его буквально замещает анимированный портал.
                if (local < .55f) {
                    paint.setAlpha((int) (255 * alpha * (1f - (local - .18f) / .37f)));
                    canvas.drawBitmap(bitmap, src, dst, paint);
                }
                final float portalAlpha = clamp01((local - .18f) / .24f) * alpha;
                glow.setStyle(Paint.Style.FILL);
                glow.setColor(((cx + cy) & 1) == 0 ? 0xFF42106F : 0xFF7B25B8);
                glow.setAlpha((int) (255 * portalAlpha));
                canvas.drawRect(dst, glow);
                glow.setColor(0xFFC15BFF);
                glow.setAlpha((int) (145 * portalAlpha * (.65f + .35f * (float) Math.sin(t * 18f + a))));
                canvas.drawRect(dst.left + w * .18f, dst.top + h * .18f, dst.right - w * .22f, dst.bottom - h * .22f, glow);
                glow.setAlpha(255);
            } else {
                canvas.drawBitmap(bitmap, src, dst, paint);
            }
            if (transformed) {
                canvas.restore();
            }
        }

        if (effect == PengramConfig.DELETE_EFFECT_BURN) {
            drawFireLine(canvas, t);
        }
    }

    /** Блочная рамка фиолетового портала собирается вокруг сообщения и остаётся, пока оно осыпается внутрь. */
    private void drawPortalBlocks(Canvas canvas, float t) {
        final float appear = clamp01(t / .2f);
        final float block = Math.max(AndroidUtilities.dp(7), Math.min(AndroidUtilities.dp(13), Math.min(bmpW, bmpH) / 7f));
        glow.setStyle(Paint.Style.FILL);
        for (float x = 0; x < bmpW; x += block) {
            drawPortalBlock(canvas, x, -block * .72f, block, appear, (int) (x / block));
            drawPortalBlock(canvas, x, bmpH - block * .28f, block, appear, (int) (x / block) + 17);
        }
        for (float y = block; y < bmpH - block; y += block) {
            drawPortalBlock(canvas, -block * .72f, y, block, appear, (int) (y / block) + 31);
            drawPortalBlock(canvas, bmpW - block * .28f, y, block, appear, (int) (y / block) + 47);
        }
        glow.setAlpha(255);
    }

    private void drawPortalBlock(Canvas canvas, float x, float y, float size, float appear, int seed) {
        final float phase = .72f + .28f * (float) Math.sin(seed * 2.17f + appear * 9f);
        glow.setColor((seed & 1) == 0 ? 0xFF32105E : 0xFF6D21A8);
        glow.setAlpha((int) (255 * appear));
        canvas.drawRect(x, y, x + size, y + size, glow);
        glow.setColor(0xFFB34CFF);
        glow.setAlpha((int) (150 * appear * phase));
        canvas.drawRect(x + size * .18f, y + size * .18f, x + size * .58f, y + size * .58f, glow);
    }

    /** у «сгорания» есть живая линия огня, которая съедает сообщение снизу вверх */
    private void drawFireLine(Canvas canvas, float t) {
        final float edge = bmpH * (1f - Math.min(1f, t * 1.25f));
        if (edge <= 0 || t >= 0.92f) {
            return;
        }
        final float band = AndroidUtilities.dp(22);
        firePath.reset();
        firePath.moveTo(0, edge + band);
        final int steps = 16;
        for (int a = 0; a <= steps; ++a) {
            final float x = bmpW * a / (float) steps;
            final float wobble = (float) Math.sin(t * 9f + a * 1.3f) * AndroidUtilities.dp(3)
                    + (float) Math.sin(t * 17f + a * 0.7f) * AndroidUtilities.dp(2);
            firePath.lineTo(x, edge + wobble);
        }
        firePath.lineTo(bmpW, edge + band);
        firePath.close();

        fireMatrix.setTranslate(0, edge);
        fireShader.setLocalMatrix(fireMatrix);
        glow.setShader(fireShader);
        glow.setAlpha(255);
        canvas.drawPath(firePath, glow);
        glow.setShader(null);
    }

    // ------------------------------------------------------- новые эффекты

    /** Minecraft: блок трескается, разлетается кубиками и сыплет пиксельной крошкой */
    private void drawVoxels(Canvas canvas, float t) {
        if (voxelOn == null) {
            drawCells(canvas, t);
            return;
        }
        final float crack = clamp01(t / 0.18f);
        final float fly = clamp01((t - 0.18f) / 0.82f);

        if (fly <= 0f) {
            // фаза «добывания»: блок подрагивает по пиксельной сетке и покрывается сколами
            final float step = voxelSize * 0.2f;
            final int phase = (int) (crack * 9f);
            canvas.save();
            canvas.translate((phase % 2 == 0 ? -step : step) * crack, (phase % 3 == 0 ? step : 0) * crack * 0.5f);
            pixelPaint.setColorFilter(null);
            pixelPaint.setAlpha(255);
            canvas.drawBitmap(bitmap, 0, 0, pixelPaint);
            // сколы: тёмные квадратики, их становится больше
            pixelPaint.setStyle(Paint.Style.FILL);
            final int cracks = (int) (crack * (partX == null ? 0 : partX.length) * 0.6f);
            for (int a = 0; a < cracks; ++a) {
                final float size = voxelSize * (0.35f + (a % 3) * 0.18f);
                pixelPaint.setColor(0x66000000);
                canvas.drawRect(partX[a], partY[a], partX[a] + size, partY[a] + size, pixelPaint);
            }
            canvas.restore();
            return;
        }

        final float gravity = AndroidUtilities.dpf2(210f);
        pixelPaint.setColorFilter(null);
        for (int a = 0; a < voxelOn.length; ++a) {
            if (!voxelOn[a]) {
                continue;
            }
            final float delay = voxelDelay[a];
            final float local = delay >= 1f ? 0f : clamp01((fly - delay) / (1f - delay));
            if (local <= 0f) {
                continue;
            }
            float alpha = local > 0.78f ? clamp01((1f - local) / 0.22f) : 1f;
            if (alpha <= 0.01f) {
                continue;
            }
            final int col = a % voxelCols;
            final int row = a / voxelCols;
            final float left = col * voxelSize;
            final float top = row * voxelSize;
            final float dx = voxelVx[a] * local;
            final float dy = voxelVy[a] * local + gravity * local * local;
            alpha *= edgeFade(left + dx, top + dy, voxelSize, voxelSize);
            if (alpha <= 0.01f) {
                continue;
            }
            // кубик «усыхает» — ровно как исчезающие частицы блока в Minecraft
            final float scale = 1f - 0.55f * local * local;
            final float inset = voxelSize * (1f - scale) / 2f;
            src.set((int) left, (int) top,
                    (int) Math.min(bmpW, left + voxelSize), (int) Math.min(bmpH, top + voxelSize));
            if (src.width() <= 0 || src.height() <= 0) {
                continue;
            }
            dst.set(left + dx + inset, top + dy + inset,
                    left + dx + voxelSize - inset, top + dy + voxelSize - inset);
            pixelPaint.setAlpha((int) (255 * alpha));
            canvas.drawBitmap(bitmap, src, dst, pixelPaint);
        }

        if (partX != null) {
            pixelPaint.setStyle(Paint.Style.FILL);
            pixelPaint.setColorFilter(null);
            final float pg = AndroidUtilities.dpf2(260f);
            for (int a = 0; a < partX.length; ++a) {
                final float delay = partDelay[a];
                final float local = clamp01((fly - delay) / (1f - delay));
                if (local <= 0f) {
                    continue;
                }
                float alpha = local > 0.6f ? clamp01((1f - local) / 0.4f) : 1f;
                final float x = partX[a] + partVx[a] * local;
                final float y = partY[a] + partVy[a] * local + pg * local * local;
                alpha *= edgeFade(x, y, partSize[a], partSize[a]);
                if (alpha <= 0.01f) {
                    continue;
                }
                final float size = partSize[a] * (1f - 0.35f * local);
                pixelPaint.setColor(partColor[a]);
                pixelPaint.setAlpha((int) (255 * alpha));
                canvas.drawRect(x, y, x + size, y + size, pixelPaint);
            }
        }
        pixelPaint.setAlpha(255);
    }

    /** Portal 2: оранжевый портал снизу глотает сообщение, синий сверху его выплёвывает */
    private void drawPortalGun(Canvas canvas, float t) {
        if (sparkAngle == null) {
            drawCells(canvas, t);
            return;
        }
        final int orange = 0xFFFF8A1E;
        final int blue = 0xFF2FA8FF;

        final float openA = clamp01(t / 0.13f) * (1f - clamp01((t - 0.82f) / 0.18f));
        final float openB = clamp01((t - 0.33f) / 0.13f) * (1f - clamp01((t - 0.9f) / 0.1f));
        final float spin = t * 520f;

        // 1. сообщение проваливается в оранжевый портал — всё ниже его плоскости срезается
        final float fall = clamp01((t - 0.1f) / 0.42f);
        if (fall < 1f) {
            final float e = CubicBezierInterpolator.EASE_IN.getInterpolation(fall);
            final float travel = portalAy + AndroidUtilities.dpf2(6f);
            canvas.save();
            canvas.clipRect(-bmpW, -bmpH * 3f, bmpW * 2f, portalAy);
            canvas.translate((portalAx - bmpW / 2f) * e * 0.4f, travel * e);
            canvas.scale(1f - 0.14f * e, 1f - 0.08f * e, bmpW / 2f, bmpH);
            paint.setAlpha(255);
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
        }

        // 2. и вылетает из синего — уже меньше и с разгоном
        final float out = clamp01((t - 0.4f) / 0.46f);
        if (out > 0f) {
            final float e = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(out);
            final float scale = 0.74f - 0.22f * e;
            canvas.save();
            canvas.clipRect(-bmpW, portalBy, bmpW * 2f, bmpH * 3f);
            canvas.translate(portalBx - bmpW / 2f + AndroidUtilities.dpf2(26f) * e,
                    portalBy - bmpH * scale + (bmpH * scale + AndroidUtilities.dpf2(54f)) * e);
            canvas.rotate(-10f * e, bmpW / 2f, bmpH / 2f);
            canvas.scale(scale, scale, bmpW / 2f, 0);
            paint.setAlpha((int) (255 * clamp01((1f - out) / 0.3f)));
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
            paint.setAlpha(255);
        }

        // 3. сами порталы — поверх всего
        drawPortalOval(canvas, portalAx, portalAy, portalArx, portalAry, openA, orange, spin);
        drawPortalOval(canvas, portalBx, portalBy, portalBrx, portalBry, openB, blue, -spin * 0.8f);

        // 4. искры затягивает в оранжевый портал
        glow.setStyle(Paint.Style.FILL);
        glow.setColorFilter(null);
        for (int a = 0; a < sparkAngle.length; ++a) {
            final float local = clamp01((t - 0.06f - (a % 7) * 0.02f) / 0.6f);
            if (local <= 0f || local >= 1f) {
                continue;
            }
            final float radius = sparkRadius[a] * (1f - local);
            final double angle = Math.toRadians(sparkAngle[a] + sparkSpeed[a] * local);
            final float x = portalAx + (float) Math.cos(angle) * portalArx * radius;
            final float y = portalAy + (float) Math.sin(angle) * portalAry * radius * 2.6f - portalAry * radius;
            glow.setColor(orange);
            glow.setAlpha((int) (235 * clamp01(1f - local) * edgeFade(x, y, sparkSize[a], sparkSize[a])));
            canvas.drawCircle(x, y, sparkSize[a] * (1f - 0.4f * local), glow);
        }
        glow.setAlpha(255);
    }

    /** светящееся «окно» портала: тёмная дыра, кольца и закрученная дымка */
    private void drawPortalOval(Canvas canvas, float cx, float cy, float rx, float ry, float open, int color, float spin) {
        if (open <= 0.004f) {
            return;
        }
        final float sx = rx * (0.15f + 0.85f * open);
        final float sy = ry * (0.25f + 0.75f * open);
        oval.set(cx - sx, cy - sy, cx + sx, cy + sy);

        glow.setColorFilter(null);
        glow.setStyle(Paint.Style.FILL);
        glow.setColor(0xFF0B0C14);
        glow.setAlpha((int) (225 * open));
        canvas.drawOval(oval, glow);

        glow.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; ++i) {
            glow.setStrokeWidth(AndroidUtilities.dpf2(2.2f + i * 3.4f));
            glow.setColor(color);
            glow.setAlpha((int) ((i == 0 ? 240 : i == 1 ? 86 : 34) * open));
            canvas.drawOval(oval, glow);
        }

        glow.setStrokeWidth(AndroidUtilities.dpf2(1.4f));
        for (int i = 0; i < 5; ++i) {
            final float k = 0.36f + i * 0.13f;
            oval.set(cx - sx * k, cy - sy * k, cx + sx * k, cy + sy * k);
            glow.setColor(color);
            glow.setAlpha((int) ((78 - i * 11) * open));
            canvas.drawArc(oval, spin * (1f + i * 0.33f) + i * 57f, 110f + i * 24f, false, glow);
        }
        glow.setStyle(Paint.Style.FILL);
        glow.setAlpha(255);
    }

    /** стекло: трещины по Вороному, затем осколки разлетаются, кувыркаясь и ловя блик */
    private void drawVoronoi(Canvas canvas, float t) {
        if (piecePaths == null || pieceW == null) {
            drawCells(canvas, t);
            return;
        }
        final float crack = clamp01(t / 0.16f);
        final float fly = clamp01((t - 0.16f) / 0.84f);

        if (fly <= 0f) {
            paint.setAlpha(255);
            canvas.drawBitmap(bitmap, 0, 0, paint);
            if (crackPath != null) {
                glow.setColorFilter(null);
                glow.setStyle(Paint.Style.STROKE);
                glow.setStrokeWidth(AndroidUtilities.dpf2(1.2f));
                glow.setColor(0xFFFFFFFF);
                glow.setAlpha((int) (200 * crack));
                canvas.drawPath(crackPath, glow);
                glow.setStyle(Paint.Style.FILL);
                glow.setAlpha(255);
            }
            return;
        }

        final float gravity = AndroidUtilities.dpf2(120f);
        for (int a = 0; a < piecePaths.length; ++a) {
            final android.graphics.Path path = piecePaths[a];
            if (path == null) {
                continue;
            }
            final float delay = pieceDelay[a];
            final float local = delay >= 1f ? 0f : clamp01((fly - delay) / (1f - delay));
            if (local <= 0f) {
                continue;
            }
            float alpha = local >= 0.7f ? clamp01((1f - local) / 0.3f) : 1f;
            if (alpha <= 0.01f) {
                continue;
            }
            final float dx = pieceVx[a] * local;
            final float dy = pieceVy[a] * local + gravity * local * local;
            alpha *= edgeFade(pieceX[a] + dx, pieceY[a] + dy, pieceW[a], pieceH[a]);
            if (alpha <= 0.01f) {
                continue;
            }
            // осколок крутится в плоскости и заодно кувыркается — отсюда сжатие по X
            final float flip = 0.45f + 0.55f * Math.abs((float) Math.cos(local * pieceFlip[a] * 2.4f));
            canvas.save();
            canvas.translate(dx, dy);
            canvas.rotate(pieceSpin[a] * local, pieceCx[a], pieceCy[a]);
            canvas.scale(flip, 1f, pieceCx[a], pieceCy[a]);
            canvas.save();
            canvas.clipPath(path);
            paint.setAlpha((int) (255 * alpha));
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
            // блик по кромке: пока осколок свежий, грань ловит свет
            glow.setColorFilter(null);
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(AndroidUtilities.dpf2(1.1f));
            glow.setColor(0xFFFFFFFF);
            glow.setAlpha((int) (130 * alpha * clamp01(1f - local * 1.2f)));
            canvas.drawPath(path, glow);
            glow.setStyle(Paint.Style.FILL);
            glow.setAlpha(255);
            canvas.restore();
        }
        paint.setAlpha(255);
    }

    /**
     * Чем ближе клетка к краю видимой области, тем она прозрачнее:
     * так ничего не «обрубается» и не вылезает за экран.
     */
    private float edgeFade(float x, float y, float w, float h) {
        if (!hasBounds) {
            return 1f;
        }
        final float left = originX + x;
        final float top = originY + y;
        final float right = left + w;
        final float bottom = top + h;
        final float margin = AndroidUtilities.dp(18);
        float fade = 1f;
        fade = Math.min(fade, clamp01((right - bounds.left) / margin));
        fade = Math.min(fade, clamp01((bounds.right - left) / margin));
        fade = Math.min(fade, clamp01((bottom - bounds.top) / margin));
        fade = Math.min(fade, clamp01((bounds.bottom - top) / margin));
        return fade;
    }

    private static float clamp01(float value) {
        return value < 0f ? 0f : value > 1f ? 1f : value;
    }

    /**
     * Куда лечь снимку и где проходит граница — всё в координатах окна.
     * Перед каждым кадром пересчитываем на свои координаты, поэтому неважно,
     * куда именно контейнер положил саму накладку.
     */
    public void setGeometryInWindow(float x, float y, RectF clipInWindow) {
        windowX = x;
        windowY = y;
        if (clipInWindow != null && clipInWindow.width() > 0 && clipInWindow.height() > 0) {
            windowClip.set(clipInWindow);
            hasBounds = true;
        }
        syncGeometry();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        selfLocationCached = false;
    }

    /** перевод координат окна в свои: вызывается каждый кадр */
    private void syncGeometry() {
        if (!selfLocationCached) {
            try {
                getLocationInWindow(selfAt);
                selfLocationCached = true;
            } catch (Throwable e) {
                selfAt[0] = 0;
                selfAt[1] = 0;
            }
        }
        originX = windowX - selfAt[0];
        originY = windowY - selfAt[1];
        if (hasBounds) {
            bounds.set(windowClip.left - selfAt[0], windowClip.top - selfAt[1],
                    windowClip.right - selfAt[0], windowClip.bottom - selfAt[1]);
        }
    }

    /** подписаться на прокрутку списка, чтобы эффект ехал вместе с сообщениями */
    private void followScroll(androidx.recyclerview.widget.RecyclerView list) {
        followList = list;
        scrollListener = new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(androidx.recyclerview.widget.RecyclerView recyclerView, int dx, int dy) {
                // следуем только за живой прокруткой; служебные сдвиги списка
                // после удаления сообщения эффект двигать не должны
                if (recyclerView.getScrollState() == androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE) {
                    return;
                }
                windowX -= dx;
                windowY -= dy;
                invalidate();
            }
        };
        list.addOnScrollListener(scrollListener);
    }

    private void stopFollowing() {
        if (followList != null && scrollListener != null) {
            try {
                followList.removeOnScrollListener(scrollListener);
            } catch (Throwable ignore) {
            }
        }
        followList = null;
        scrollListener = null;
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        stopFollowing();
        final Runnable done = whenDone;
        whenDone = null;
        setVisibility(GONE);
        AndroidUtilities.runOnUIThread(() -> {
            AndroidUtilities.removeFromParent(this);
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            if (done != null) {
                done.run();
            }
        });
    }

    // ------------------------------------------------------------- запуск

    /** снять вид в картинку: дальше анимация живёт сама, исходник можно убирать */
    public static Bitmap snapshot(View view) {
        return snapshot(view, null);
    }

    /**
     * Снимок именно сообщения, а не всей строки списка.
     * У ячейки чата спрашиваем точные границы пузыря — ровно так же, как это
     * делает телеграмовский «танос». В offset возвращается сдвиг снимка
     * относительно левого верхнего угла вида.
     */
    public static Bitmap snapshot(View view, int[] offset) {
        if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return null;
        }
        if (offset != null) {
            offset[0] = 0;
            offset[1] = 0;
        }
        try {
            int left = 0;
            int top = 0;
            int right = view.getWidth();
            int bottom = view.getHeight();
            if (view instanceof org.telegram.ui.Cells.ChatMessageCell) {
                final org.telegram.ui.Cells.ChatMessageCell cell = (org.telegram.ui.Cells.ChatMessageCell) view;
                final int pad = AndroidUtilities.dp(2);
                final int bl = cell.getBackgroundDrawableLeft() - pad;
                final int br = cell.getBackgroundDrawableRight() + pad;
                final int bt = cell.getBackgroundDrawableTop() - pad;
                final int bb = cell.getBackgroundDrawableBottom() + pad;
                if (br - bl > AndroidUtilities.dp(16) && bb - bt > AndroidUtilities.dp(12)) {
                    left = Math.max(0, bl);
                    top = Math.max(0, bt);
                    right = Math.min(view.getWidth(), br);
                    bottom = Math.min(view.getHeight(), bb);
                }
            }
            final int w = Math.min(right - left, AndroidUtilities.displaySize.x);
            final int h = Math.min(bottom - top, (int) (AndroidUtilities.displaySize.y * 1.2f));
            if (w <= 0 || h <= 0) {
                return null;
            }
            if ((long) w * h > 5_000_000L) {
                // Гигантский снимок одним куском уходит в GPU-текстуру — прямой путь
                // к EGL_BAD_ALLOC на ограниченных драйверах. Эффект пропускаем:
                // сообщение удалится обычным способом.
                return null;
            }
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(bitmap);
            if (left != 0 || top != 0) {
                canvas.translate(-left, -top);
            }
            view.draw(canvas);
            if (offset != null) {
                offset[0] = left;
                offset[1] = top;
            }
            return bitmap;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Ячейка списка занимает всю ширину экрана, а само сообщение — только пузырь
     * где-то внутри. Поэтому снимок обрезаем по непрозрачному содержимому:
     * иначе эффект рисуется по всей строке и выглядит «мимо сообщения».
     * В offset возвращается сдвиг обрезки относительно левого верхнего угла вида.
     */
    private static Bitmap cropToContent(Bitmap bitmap, int[] offset) {
        offset[0] = 0;
        offset[1] = 0;
        if (bitmap == null) {
            return null;
        }
        try {
            final int w = bitmap.getWidth();
            final int h = bitmap.getHeight();
            if (w <= 2 || h <= 2) {
                return bitmap;
            }
            final int step = h > 400 ? 3 : 2;
            final int[] row = new int[w];
            int left = w, top = -1, right = -1, bottom = -1;
            for (int y = 0; y < h; y += step) {
                bitmap.getPixels(row, 0, w, 0, y, w, 1);
                int rowLeft = -1, rowRight = -1;
                for (int x = 0; x < w; ++x) {
                    if ((row[x] >>> 24) > 8) {
                        if (rowLeft < 0) {
                            rowLeft = x;
                        }
                        rowRight = x;
                    }
                }
                if (rowLeft < 0) {
                    continue;
                }
                if (top < 0) {
                    top = y;
                }
                bottom = y;
                left = Math.min(left, rowLeft);
                right = Math.max(right, rowRight);
            }
            if (top < 0 || right < 0) {
                return bitmap;   // пустой снимок — пусть решает вызывающий
            }
            final int pad = AndroidUtilities.dp(2);
            left = Math.max(0, left - pad);
            top = Math.max(0, top - step - pad);
            right = Math.min(w - 1, right + pad);
            bottom = Math.min(h - 1, bottom + step + pad);
            final int cw = right - left + 1;
            final int ch = bottom - top + 1;
            if (cw <= 0 || ch <= 0 || (cw == w && ch == h)) {
                return bitmap;
            }
            final Bitmap cropped = Bitmap.createBitmap(bitmap, left, top, cw, ch);
            if (cropped != bitmap) {
                bitmap.recycle();
            }
            offset[0] = left;
            offset[1] = top;
            return cropped;
        } catch (Throwable e) {
            return bitmap;
        }
    }

    /**
     * Проиграть эффект поверх контейнера на месте указанного вида.
     * Сам вид после этого может исчезнуть — анимация уже живёт отдельно.
     */
    public static boolean play(ViewGroup container, View view, int effect) {
        return play(container, view, effect, null);
    }

    /**
     * То же самое, но с явной областью, за которую выходить нельзя
     * (чат отдаёт сюда полосу между шапкой и полем ввода).
     */
    public static boolean play(ViewGroup container, View view, int effect, RectF clipInWindow) {
        return play(container, view, effect, clipInWindow, 0);
    }

    /**
     * То же самое, но эффект стартует с задержкой — так пачка удалений уходит волной,
     * а не мигает вся разом.
     */
    public static boolean play(ViewGroup container, View view, int effect, RectF clipInWindow, long startDelayMs) {
        if (container == null || view == null || effect == PengramConfig.DELETE_EFFECT_NONE) {
            return false;
        }
        final int[] shot = new int[2];
        final int[] crop = new int[2];
        final Bitmap bitmap = cropToContent(snapshot(view, shot), crop);
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() <= 1 || bitmap.getHeight() <= 1) {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            return false;
        }

        // всё считаем в координатах окна: так эффект ложится ровно на сообщение,
        // куда бы контейнер ни положил саму накладку
        final int[] from = new int[2];
        view.getLocationInWindow(from);
        final float winX = from[0] + shot[0] + crop[0];
        final float winY = from[1] + shot[1] + crop[1];

        final RectF clip = new RectF();
        final ViewParent parent = view.getParent();
        final View frame = parent instanceof View ? (View) parent : container;
        final int[] frameAt = new int[2];
        frame.getLocationInWindow(frameAt);
        clip.set(frameAt[0], frameAt[1], frameAt[0] + frame.getWidth(), frameAt[1] + frame.getHeight());
        if (clipInWindow != null && clipInWindow.width() > 0 && clipInWindow.height() > 0) {
            clip.set(Math.max(clip.left, clipInWindow.left),
                    Math.max(clip.top, clipInWindow.top),
                    Math.min(clip.right, clipInWindow.right),
                    Math.min(clip.bottom, clipInWindow.bottom));
        }
        if (clip.width() <= 0 || clip.height() <= 0) {
            bitmap.recycle();
            return false;
        }

        final PengramDeleteEffectView effectView = new PengramDeleteEffectView(container.getContext(), bitmap, effect);
        final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        try {
            container.addView(effectView, lp);
        } catch (Throwable e) {
            bitmap.recycle();
            return false;
        }
        effectView.startDelay = Math.max(0, startDelayMs);
        effectView.setGeometryInWindow(winX, winY, clip);
        if (parent instanceof androidx.recyclerview.widget.RecyclerView) {
            effectView.followScroll((androidx.recyclerview.widget.RecyclerView) parent);
        }
        effectView.start(null);
        return true;
    }
}
