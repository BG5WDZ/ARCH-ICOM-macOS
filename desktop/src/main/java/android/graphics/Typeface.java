// SPDX-License-Identifier: GPL-3.0-only
package android.graphics;

import java.awt.Font;

public class Typeface {
    public static final Typeface DEFAULT = new Typeface(Font.PLAIN);
    public static final Typeface DEFAULT_BOLD = new Typeface(Font.BOLD);
    final int style;
    private Typeface(int style) { this.style = style; }
    Font font(float size) { return new Font(Font.SANS_SERIF, style, Math.max(1, Math.round(size))); }
}
