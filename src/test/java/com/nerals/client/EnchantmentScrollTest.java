package com.nerals.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnchantmentScrollTest {
    @Test
    void dragMaintainsGrabPointAndClampsAtBothEnds() {
        for (int visible : new int[]{1, 6, 9, 16, 36}) {
            for (int total : new int[]{visible + 1, 42, 500}) {
                int height = visible * 24;
                var scroll = new EnchantmentScroll(285, 40, height, visible, total, 0);
                assertTrue(scroll.visible());
                assertTrue(scroll.thumbHeight >= 14);
                int grab = scroll.thumbHeight - 2;
                assertTrue(scroll.press(291, scroll.thumbTop() + grab));
                assertEquals(0, scroll.firstRow());
                scroll.drag(40 + grab + (height - scroll.thumbHeight) / 2.0);
                assertEquals(Math.round((total - visible) / 2.0), scroll.firstRow());
                scroll.drag(40 + height + 100);
                assertEquals(total - visible, scroll.firstRow());
                assertEquals(40 + height, scroll.thumbTop() + scroll.thumbHeight);
                scroll.drag(-100);
                assertEquals(0, scroll.firstRow());
                scroll.release();
                scroll.drag(9999);
                assertEquals(0, scroll.firstRow());
            }
        }
    }

    @Test
    void trackClickWheelAndResizeUseTheSameRange() {
        var scroll = new EnchantmentScroll(100, 50, 144, 6, 42, 0);
        assertFalse(scroll.press(99, 55));
        assertTrue(scroll.press(103, 193));
        scroll.release();
        assertEquals(36, scroll.firstRow());
        scroll.wheel(1);
        assertEquals(35, scroll.firstRow());
        var resized = new EnchantmentScroll(110, 30, 600, 25, 42, scroll.firstRow());
        assertEquals(17, resized.firstRow());
        var allFit = new EnchantmentScroll(110, 30, 1008, 42, 42, resized.firstRow());
        assertFalse(allFit.visible());
        assertFalse(allFit.press(114, 35));
        assertEquals(0, allFit.firstRow());
    }
}
