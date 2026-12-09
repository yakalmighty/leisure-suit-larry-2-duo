package org.pocketorganizer;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

final class ScratchCover extends Drawable implements View.OnTouchListener {
    static final int COATING_COLOR = 0xffaeb6bd;
    private static final int COLUMNS = 24;
    private static final int ROWS = 8;
    private static final int REQUIRED = COLUMNS * ROWS * 45 / 100;
    private final Paint coating = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eraser = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path scratches = new Path();
    private final boolean[] cleared = new boolean[COLUMNS * ROWS];
    private final Runnable reveal;
    private float startX, startY, lastX, lastY;
    private int clearedCount;
    private boolean scratching;

    ScratchCover(Typeface typeface, Runnable reveal) {
        this.reveal = reveal;
        coating.setTypeface(typeface);
        coating.setTextAlign(Paint.Align.CENTER);
        eraser.setStyle(Paint.Style.STROKE);
        eraser.setStrokeCap(Paint.Cap.ROUND);
        eraser.setStrokeJoin(Paint.Join.ROUND);
        eraser.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        int layer = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, null);
        coating.setColor(COATING_COLOR);
        canvas.drawRect(bounds, coating);
        coating.setColor(0xffc9d0d5);
        int clip = canvas.save();
        canvas.clipRect(bounds);
        float spacing = Math.max(7, bounds.height() / 7f);
        for (float x = bounds.left - bounds.height(); x < bounds.right; x += spacing)
            canvas.drawLine(x, bounds.bottom, x + bounds.height(), bounds.top, coating);
        canvas.restoreToCount(clip);
        coating.setTextSize(Math.min(bounds.height() * .40f, bounds.width() / 8f));
        coating.setColor(0xff252f39);
        canvas.drawText("SCRATCH HERE", bounds.exactCenterX(),
                bounds.exactCenterY() - (coating.ascent() + coating.descent()) / 2, coating);
        eraser.setStrokeWidth(radius() * 2);
        canvas.drawPath(scratches, eraser);
        canvas.restoreToCount(layer);
    }

    private float radius() {
        return Math.min(getBounds().height() * .29f, getBounds().width() * .2f);
    }

    @Override public boolean onTouch(View view, MotionEvent event) {
        float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = x;
                startY = y;
                scratching = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!scratching) {
                    float dx = Math.abs(x - startX), dy = Math.abs(y - startY);
                    int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
                    if (Math.max(dx, dy) < slop || dy > dx) return true;
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    scratching = true;
                    lastX = startX;
                    lastY = startY;
                    scratches.moveTo(startX, startY);
                }
                for (int i = 0; i < event.getHistorySize(); i++)
                    scratch(event.getHistoricalX(i), event.getHistoricalY(i));
                scratch(x, y);
                invalidateSelf();
                return true;
            case MotionEvent.ACTION_UP:
                if (scratching) scratch(x, y);
                // Keep the finishing stroke separate from the tap that executes a hint.
                if (clearedCount >= REQUIRED) reveal.run();
                else invalidateSelf();
                scratching = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                scratching = false;
                return true;
            default:
                return true;
        }
    }

    private void scratch(float x, float y) {
        scratches.lineTo(x, y);
        Rect bounds = getBounds();
        float dx = x - lastX, dy = y - lastY;
        float lengthSquared = dx * dx + dy * dy;
        if (lengthSquared == 0) return;
        float radiusSquared = radius() * radius();
        for (int row = 0; row < ROWS; row++) {
            float sampleY = bounds.top + (row + .5f) * bounds.height() / ROWS - lastY;
            for (int col = 0; col < COLUMNS; col++) {
                int index = row * COLUMNS + col;
                if (cleared[index]) continue;
                float sampleX = bounds.left + (col + .5f) * bounds.width() / COLUMNS - lastX;
                float along = Math.max(0, Math.min(1, (sampleX * dx + sampleY * dy) / lengthSquared));
                float distanceX = sampleX - along * dx;
                float distanceY = sampleY - along * dy;
                if (distanceX * distanceX + distanceY * distanceY <= radiusSquared) {
                    cleared[index] = true;
                    clearedCount++;
                }
            }
        }
        lastX = x;
        lastY = y;
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
