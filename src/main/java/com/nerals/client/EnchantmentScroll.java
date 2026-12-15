package com.nerals.client;

/** Maps a whole-row viewport to a draggable thumb in scaled GUI coordinates. */
final class EnchantmentScroll {
    static final int WIDTH = 12;
    private static final int MIN_THUMB = 14;

    final int left;
    final int top;
    final int height;
    final int thumbHeight;
    private final int maxRow;
    private int firstRow;
    private double grabOffset = -1;

    EnchantmentScroll(int left, int top, int height, int visible, int total, int previousRow) {
        this.left = left;
        this.top = top;
        this.height = height;
        maxRow = Math.max(0, total - visible);
        firstRow = Math.clamp(previousRow, 0, maxRow);
        thumbHeight = maxRow == 0 ? height : Math.clamp((long) height * visible / total, MIN_THUMB, height - 1);
    }

    boolean visible() {
        return maxRow > 0;
    }

    int firstRow() {
        return firstRow;
    }

    int thumbTop() {
        return visible() ? top + (int) Math.round((double) firstRow * (height - thumbHeight) / maxRow) : top;
    }

    boolean contains(double x, double y) {
        return visible() && x >= left && x < left + WIDTH && y >= top && y < top + height;
    }

    boolean dragging() {
        return grabOffset >= 0;
    }

    boolean press(double x, double y) {
        if (!contains(x, y)) {
            return false;
        }
        double offset = y - thumbTop();
        if (offset >= 0 && offset < thumbHeight) {
            grabOffset = offset;
        } else {
            grabOffset = thumbHeight / 2.0;
            drag(y);
        }
        return true;
    }

    void drag(double y) {
        if (dragging()) {
            double progress = (y - grabOffset - top) / (height - thumbHeight);
            firstRow = Math.clamp(Math.round(progress * maxRow), 0, maxRow);
        }
    }

    void release() {
        grabOffset = -1;
    }

    void wheel(double amount) {
        if (!dragging()) {
            firstRow = Math.clamp(firstRow - (int) Math.signum(amount), 0, maxRow);
        }
    }
}
