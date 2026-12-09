package org.pocketorganizer;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** A translucent CRT overlay that covers a display's content and controls. */
final class CrtFilter extends Drawable {
    private final Paint vignette = new Paint();
    private final Paint scanline = new Paint();

    CrtFilter() {
        vignette.setShader(new RadialGradient(.5f, .5f, .72f,
            new int[]{0x00000000, 0x00000000, 0x40000000},
            new float[]{0f, .56f, 1f}, Shader.TileMode.CLAMP));
        scanline.setColor(0x30000000);
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        int saved = canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(bounds.width(), bounds.height());
        canvas.drawRect(0f, 0f, 1f, 1f, vignette);
        canvas.restoreToCount(saved);

        for (int y = bounds.top + 2; y < bounds.bottom; y += 5)
            canvas.drawRect(bounds.left, y, bounds.right, Math.min(y + 2, bounds.bottom), scanline);
    }

    @Override public void setAlpha(int alpha) {
        vignette.setAlpha(alpha);
        scanline.setAlpha(alpha * 48 / 255);
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        vignette.setColorFilter(filter);
        scanline.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
