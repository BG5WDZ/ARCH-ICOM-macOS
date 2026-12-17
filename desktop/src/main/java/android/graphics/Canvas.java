// SPDX-License-Identifier: GPL-3.0-only
package android.graphics;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

public class Canvas {
    private final BufferedImage target;
    private final Graphics2D g;

    public Canvas(Bitmap bitmap) {
        this.target = bitmap.internalImage();
        this.g = target.createGraphics();
        this.g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    public void drawColor(int color) {
        g.setColor(new Color(color, true));
        g.fillRect(0, 0, target.getWidth(), target.getHeight());
    }

    public void drawBitmap(Bitmap src, Rect srcRect, Rect dstRect, Paint paint) {
        BufferedImage img = src.internalImage();
        if (srcRect == null) srcRect = new Rect(0, 0, img.getWidth(), img.getHeight());
        if (dstRect == null) dstRect = new Rect(0, 0, img.getWidth(), img.getHeight());
        if (paint != null && (paint.style == Paint.Style.STROKE || paint.style == Paint.Style.FILL_AND_STROKE)) {
            g.setColor(new Color(paint.color, true));
            g.setStroke(new java.awt.BasicStroke(Math.max(1f, paint.strokeWidth)));
            g.drawImage(img, dstRect.left, dstRect.top, dstRect.right, dstRect.bottom,
                    srcRect.left, srcRect.top, srcRect.right, srcRect.bottom, null);
        } else {
            g.drawImage(img, dstRect.left, dstRect.top, dstRect.right, dstRect.bottom,
                    srcRect.left, srcRect.top, srcRect.right, srcRect.bottom, null);
        }
    }

    public void drawBitmap(Bitmap src, float left, float top, Paint paint) {
        g.drawImage(src.internalImage(), Math.round(left), Math.round(top), null);
    }

    public void drawText(String text, float x, float y, Paint paint) {
        Font font = paint.awtFont();
        g.setFont(font);
        g.setColor(new Color(paint.color, true));
        float drawX = x;
        if (paint.textAlign != Paint.Align.LEFT) {
            FontMetrics fm = g.getFontMetrics(font);
            float width = fm.stringWidth(text);
            drawX = paint.textAlign == Paint.Align.CENTER ? x - width / 2f : x - width;
        }
        if (paint.style == Paint.Style.FILL) {
            g.drawString(text, drawX, y);
        } else {
            java.awt.Shape shape = font.createGlyphVector(g.getFontRenderContext(), text).getOutline(drawX, y);
            g.setStroke(new java.awt.BasicStroke(Math.max(1f, paint.strokeWidth)));
            g.draw(shape);
            if (paint.style == Paint.Style.FILL_AND_STROKE) g.fill(shape);
        }
    }
}
