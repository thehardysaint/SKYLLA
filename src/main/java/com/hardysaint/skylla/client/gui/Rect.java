package com.hardysaint.skylla.client.gui;

/** Simple immutable GUI-space rectangle. */
public record Rect(int x, int y, int w, int h) {
    public int right() {
        return x + w;
    }

    public int bottom() {
        return y + h;
    }

    public int centerX() {
        return x + w / 2;
    }

    public int centerY() {
        return y + h / 2;
    }

    public boolean isEmpty() {
        return w <= 0 || h <= 0;
    }

    public boolean contains(final double mx, final double my) {
        return GuiDraw.inside(mx, my, x, y, w, h);
    }

    public Rect shrink(final int pad) {
        int nw = Math.max(0, w - 2 * pad);
        int nh = Math.max(0, h - 2 * pad);
        return new Rect(x + Math.min(pad, w / 2), y + Math.min(pad, h / 2), nw, nh);
    }
}
