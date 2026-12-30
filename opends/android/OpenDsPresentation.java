// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Display;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

/**
 * Secondary-display Presentation hosting the live circular minimap and touch buttons.
 * All Paint/Rect/Path objects are pre-allocated to avoid per-frame GC churn.
 */
public final class OpenDsPresentation extends Presentation {
    public interface ActionListener {
        void onZoomIn();
        void onZoomOut();
        void onTogglePause();
        void onChoice(int token);
    }

    private final Object frameLock = new Object();
    private Bitmap mapBitmap;
    private volatile int zoom;
    public void zoomBy(int delta) { zoom = Math.max(0, Math.min(4, zoom + delta)); }
    private volatile float headingDegrees;
    private volatile ActionListener listener;
    private SurfaceView surfaceView;
    OpenDsPages pages;
    volatile boolean mapVisible;

    private static final String[] CARDINALS = {"N", "E", "S", "W"};

    private final Paint bgPaint = new Paint();
    private final Paint mapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint compassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF zoomInBtn = new RectF();
    private final RectF zoomOutBtn = new RectF();
    private final RectF pauseBtn = new RectF();

    public OpenDsPresentation(Context outerContext, Display display, ActionListener listener) {
        super(outerContext, display);
        this.listener = listener;
        bgPaint.setColor(0xFF10181C);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setColor(0xFF8C7A68);
        ringPaint.setStrokeWidth(8f);
        btnPaint.setColor(0xFF233338);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(42f);
        compassPaint.setColor(Color.WHITE);
        compassPaint.setTextAlign(Paint.Align.CENTER);
        compassPaint.setTextSize(44f);
        compassPaint.setFakeBoldText(true);
    }

    /** Sets player/camera yaw in degrees (0 = North, 90 = East, 180 = South, 270 = West). */
    public void setHeadingDegrees(float yawDegrees) {
        this.headingDegrees = yawDegrees;
    }

    /**
     * Returns screen angle in degrees (0 = top/12-o'clock, increasing clockwise)
     * for cardinal index 0=N, 1=E, 2=S, 3=W given player heading yawDegrees.
     */
    public static float cardinalScreenAngle(int cardinalIndex, float yawDegrees) {
        float deg = (cardinalIndex * 90f - yawDegrees) % 360f;
        return deg < 0f ? deg + 360f : deg;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        surfaceView = new SurfaceView(getContext());
        surfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder holder) { mapVisible = true; }
            public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {}
            public void surfaceDestroyed(SurfaceHolder holder) { mapVisible = false; }
        });
        surfaceView.setOnTouchListener((v, ev) -> handleTouch(ev));
        pages = new OpenDsPages(getContext(), surfaceView, listener::onChoice);
        setContentView(pages);
    }

    public Bitmap ensureBitmap(int width, int height) {
        synchronized (frameLock) {
            if (mapBitmap == null || mapBitmap.getWidth() != width || mapBitmap.getHeight() != height) {
                if (mapBitmap != null) mapBitmap.recycle();
                mapBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
            return mapBitmap;
        }
    }

    public void presentFrame() {
        if (!mapVisible || surfaceView == null) return;
        SurfaceHolder holder = surfaceView.getHolder();
        if (holder == null || !holder.getSurface().isValid()) return;
        Canvas canvas;
        try { canvas = holder.lockCanvas(); }
        catch (IllegalArgumentException | IllegalStateException lostSurface) { return; }
        if (canvas == null) return;
        try {
            drawFrame(canvas);
        } finally {
            holder.unlockCanvasAndPost(canvas);
        }
    }

    private void drawFrame(Canvas c) {
        int w = c.getWidth();
        int h = c.getHeight();
        c.drawRect(0, 0, w, h, bgPaint);

        float unit = Math.min(w / 1280f, h / 864f);
        ringPaint.setStrokeWidth(8f * unit);
        textPaint.setTextSize(Math.min(42f * unit, w * .057f));
        compassPaint.setTextSize(44f * unit);
        float radius = Math.min(w * 0.33f, h * 0.39f);
        float cx = w * 0.40f;
        float cy = h * 0.50f;
        dstRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

        synchronized (frameLock) {
            if (mapBitmap != null && !mapBitmap.isRecycled()) {
                int step = zoom;
                int dx = mapBitmap.getWidth() * step / 12;
                int dy = mapBitmap.getHeight() * step / 12;
                srcRect.set(dx, dy, mapBitmap.getWidth() - dx, mapBitmap.getHeight() - dy);
                c.save();
                clipPath.reset();
                clipPath.addCircle(cx, cy, radius, Path.Direction.CW);
                c.clipPath(clipPath);
                c.drawBitmap(mapBitmap, srcRect, dstRect, mapPaint);
                c.restore();
            }
        }
        c.drawCircle(cx, cy, radius, ringPaint);

        // Draw synchronized N / E / S / W cardinal markers cleanly outside the bezel
        float yaw = headingDegrees;
        float labelRadius = radius + 46f * unit;
        float vOffset = -(compassPaint.descent() + compassPaint.ascent()) * 0.5f;
        for (int i = 0; i < CARDINALS.length; i++) {
            double rad = Math.toRadians(cardinalScreenAngle(i, yaw));
            float lx = cx + (float) (Math.sin(rad) * labelRadius);
            float ly = cy - (float) (Math.cos(rad) * labelRadius) + vOffset;
            c.drawText(CARDINALS[i], lx, ly, compassPaint);
        }

        float bx = w * 0.78f;
        float bw = w * 0.18f;
        float bh = h * 0.18f;
        zoomInBtn.set(bx, h * 0.14f, bx + bw, h * 0.14f + bh);
        zoomOutBtn.set(bx, h * 0.41f, bx + bw, h * 0.41f + bh);
        pauseBtn.set(bx, h * 0.68f, bx + bw, h * 0.68f + bh);

        drawButton(c, zoomInBtn, "+");
        drawButton(c, zoomOutBtn, "-");
        drawButton(c, pauseBtn, "Pause");
    }

    private void drawButton(Canvas c, RectF r, String label) {
        c.drawRoundRect(r, 12f, 12f, btnPaint);
        float ty = r.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f;
        c.drawText(label, r.centerX(), ty, textPaint);
    }

    private boolean handleTouch(MotionEvent ev) {
        if (ev.getActionMasked() != MotionEvent.ACTION_UP) return true;
        ActionListener cb = listener;
        if (cb == null) return true;
        float x = ev.getX();
        float y = ev.getY();
        if (zoomInBtn.contains(x, y)) cb.onZoomIn();
        else if (zoomOutBtn.contains(x, y)) cb.onZoomOut();
        else if (pauseBtn.contains(x, y)) cb.onTogglePause();
        return true;
    }
}
