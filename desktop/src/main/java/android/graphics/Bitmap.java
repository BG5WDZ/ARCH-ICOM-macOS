// SPDX-License-Identifier: GPL-3.0-only
// Minimal desktop compatibility layer for the Android graphics API used by the bundled SSTV codecs.
package android.graphics;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import javax.imageio.ImageIO;

public final class Bitmap {
    public enum Config { ARGB_8888 }
    public enum CompressFormat { PNG, JPEG }

    private BufferedImage image;
    private boolean recycled;

    private Bitmap(BufferedImage image) { this.image = image; }

    public static Bitmap createBitmap(int width, int height, Config config) {
        return new Bitmap(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB));
    }

    public static Bitmap createBitmap(int[] colors, int width, int height, Config config) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, width, height, colors, 0, width);
        return new Bitmap(img);
    }

    public static Bitmap createScaledBitmap(Bitmap src, int dstWidth, int dstHeight, boolean filter) {
        BufferedImage out = new BufferedImage(dstWidth, dstHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        if (filter) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src.internalImage(), 0, 0, dstWidth, dstHeight, null);
        g.dispose();
        return new Bitmap(out);
    }

    public static Bitmap fromBufferedImage(BufferedImage img) {
        BufferedImage copy = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return new Bitmap(copy);
    }

    BufferedImage internalImage() {
        if (recycled) throw new IllegalStateException("Bitmap was recycled");
        return image;
    }

    public BufferedImage toBufferedImage() { return internalImage(); }

    public int getWidth() { return internalImage().getWidth(); }
    public int getHeight() { return internalImage().getHeight(); }
    public int getPixel(int x, int y) { return internalImage().getRGB(x, y); }
    public void setPixel(int x, int y, int color) { internalImage().setRGB(x, y, color); }

    public void getPixels(int[] pixels, int offset, int stride, int x, int y, int width, int height) {
        internalImage().getRGB(x, y, width, height, pixels, offset, stride);
    }

    public void setPixels(int[] pixels, int offset, int stride, int x, int y, int width, int height) {
        internalImage().setRGB(x, y, width, height, pixels, offset, stride);
    }

    public Bitmap copy(Config config, boolean isMutable) {
        BufferedImage src = internalImage();
        BufferedImage copy = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return new Bitmap(copy);
    }

    public boolean isRecycled() { return recycled; }
    public void recycle() { recycled = true; image = null; }

    public void eraseColor(int color) {
        BufferedImage img = internalImage();
        int[] row = new int[img.getWidth()];
        java.util.Arrays.fill(row, color);
        for (int y = 0; y < img.getHeight(); y++) img.setRGB(0, y, img.getWidth(), 1, row, 0, img.getWidth());
    }

    public boolean compress(CompressFormat format, int quality, OutputStream out) {
        try {
            return ImageIO.write(internalImage(), format == CompressFormat.PNG ? "png" : "jpg", out);
        } catch (IOException e) {
            return false;
        }
    }
}
