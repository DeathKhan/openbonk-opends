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
    }

    private final Object frameLock = new Object();
    private Bitmap mapBitmap;
    private volatile ActionListener listener;
    private SurfaceView surfaceView;

    private final Paint bgPaint = new Paint();
    private final Paint mapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        surfaceView = new SurfaceView(getContext());
        surfaceView.setOnTouchListener((v, ev) -> handleTouch(ev));
        setContentView(surfaceView);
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
        if (surfaceView == null) return;
        SurfaceHolder holder = surfaceView.getHolder();
        if (holder == null || !holder.getSurface().isValid()) return;
        Canvas canvas = holder.lockCanvas();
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

        float radius = Math.min(w * 0.36f, h * 0.44f);
        float cx = w * 0.40f;
        float cy = h * 0.50f;
        dstRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

        synchronized (frameLock) {
            if (mapBitmap != null && !mapBitmap.isRecycled()) {
                srcRect.set(0, 0, mapBitmap.getWidth(), mapBitmap.getHeight());
                c.save();
                clipPath.reset();
                clipPath.addCircle(cx, cy, radius, Path.Direction.CW);
                c.clipPath(clipPath);
                c.drawBitmap(mapBitmap, srcRect, dstRect, mapPaint);
                c.restore();
            }
        }
        c.drawCircle(cx, cy, radius, ringPaint);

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
