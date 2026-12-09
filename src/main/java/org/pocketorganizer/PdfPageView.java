package org.pocketorganizer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

final class PdfPageView extends View {
    interface PageTap { void tap(float x, float y); }
    private final Bitmap page;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds = new RectF();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestures;
    private float zoom = 1, left, top;

    PdfPageView(Context context, Bitmap page) {
        this(context, page, null);
    }

    PdfPageView(Context context, Bitmap page, PageTap pageTap) {
        super(context);
        this.page = page;
        setContentDescription("PDF page. Pinch to zoom and drag to pan.");
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                zoomAt(detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        scaleDetector.setQuickScaleEnabled(false);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onScroll(MotionEvent first, MotionEvent current, float x, float y) {
                if (!scaleDetector.isInProgress() && current.getPointerCount() == 1) {
                    left -= x;
                    top -= y;
                    constrain();
                    invalidate();
                }
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent event) {
                zoomAt(zoom > 1 ? 1 / zoom : 2, event.getX(), event.getY());
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent event) {
                if (pageTap == null) return false;
                float scale = scale();
                float x = (event.getX() - left) / (page.getWidth() * scale);
                float y = (event.getY() - top) / (page.getHeight() * scale);
                if (x < 0 || x >= 1 || y < 0 || y >= 1) return false;
                pageTap.tap(x, y);
                return true;
            }
        });
    }

    void zoomBy(float factor) { zoomAt(factor, getWidth() / 2f, getHeight() / 2f); }

    private void zoomAt(float factor, float x, float y) {
        float previous = zoom;
        zoom = Math.max(1, Math.min(5, zoom * factor));
        left = x - (x - left) * zoom / previous;
        top = y - (y - top) * zoom / previous;
        constrain();
        invalidate();
    }

    private float scale() {
        return zoom * Math.min((float)getWidth() / page.getWidth(), (float)getHeight() / page.getHeight());
    }

    private void constrain() {
        float width = page.getWidth() * scale();
        float height = page.getHeight() * scale();
        left = width <= getWidth() ? (getWidth() - width) / 2 : Math.max(getWidth() - width, Math.min(0, left));
        top = height <= getHeight() ? (getHeight() - height) / 2 : Math.max(getHeight() - height, Math.min(0, top));
    }

    @Override protected void onSizeChanged(int width, int height, int previousWidth, int previousHeight) {
        constrain();
    }

    @Override protected void onDraw(Canvas canvas) {
        float scale = scale();
        bounds.set(left, top, left + page.getWidth() * scale, top + page.getHeight() * scale);
        canvas.drawBitmap(page, null, bounds, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }
}
