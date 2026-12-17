// SPDX-License-Identifier: GPL-3.0-only
package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.Rectangle2D;

public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public static final int FILTER_BITMAP_FLAG = 2;
    public enum Align { LEFT, CENTER, RIGHT }
    public enum Style { FILL, STROKE, FILL_AND_STROKE }

    public float textSize = 12f;
    public Typeface typeface = Typeface.DEFAULT;
    public Align textAlign = Align.LEFT;
    public Style style = Style.FILL;
    public float strokeWidth = 1f;
    public int color = Color.BLACK;

    public Paint() {}
    public Paint(int flags) {}

    Font awtFont() { return typeface.font(textSize); }

    public float measureText(String text) {
        if (text == null || text.isEmpty()) return 0f;
        FontRenderContext frc = new FontRenderContext(null, true, true);
        Rectangle2D bounds = awtFont().getStringBounds(text, frc);
        return (float) bounds.getWidth();
    }
}
