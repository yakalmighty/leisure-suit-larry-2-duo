package org.pocketorganizer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class TrophyIcon extends View {
    private static final String[] PIXELS = {
        "..YYYYYYY..",
        "YYYYYYYYYYY",
        "Y.YLYYYYY.Y",
        "Y.YLYYYYY.Y",
        ".YYYYYYYYY.",
        "...YYYYY...",
        "....YYY....",
        ".....Y.....",
        ".....Y.....",
        "...YYYYY...",
        "..YYYYYYY.."
    };
    private final Paint paint = new Paint();

    TrophyIcon(Context context) { super(context); }

    @Override protected void onDraw(Canvas canvas) {
        int pixel = Math.min(getWidth(), getHeight()) / PIXELS.length;
        int left = (getWidth() - pixel * PIXELS.length) / 2;
        int top = (getHeight() - pixel * PIXELS.length) / 2;
        for (int row = 0; row < PIXELS.length; row++) {
            for (int column = 0; column < PIXELS[row].length(); column++) {
                char color = PIXELS[row].charAt(column);
                if (color == '.') continue;
                paint.setColor(color == 'L' ? 0xffffffbb : 0xffffff55);
                int x = left + column * pixel, y = top + row * pixel;
                canvas.drawRect(x, y, x + pixel, y + pixel, paint);
            }
        }
    }
}
