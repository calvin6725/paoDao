package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class PreviewSelectionTest {
    @Test public void landscapeConvertsAndSupportsReverseDrag() {
        PreviewSelection s=new PreviewSelection(400,200,200,200);
        assertFalse(s.start(50,49)); assertTrue(s.start(150,125));
        PreviewSelection.Rect r=s.end(50,75);
        assertEquals(100,r.left); assertEquals(50,r.top); assertEquals(301,r.right); assertEquals(151,r.bottom);
    }
    @Test public void clampsDragToImageAndIncludesLastPixel() {
        PreviewSelection s=new PreviewSelection(100,200,200,100);
        assertTrue(s.start(75,0)); PreviewSelection.Rect r=s.end(250,120);
        assertEquals(0,r.left); assertEquals(0,r.top); assertEquals(100,r.right); assertEquals(200,r.bottom);
    }
    @Test public void tapSelectsOnePixelAndOutsideDoesNotStart() {
        PreviewSelection s=new PreviewSelection(4,4,4,4);
        assertFalse(s.start(4,1)); assertTrue(s.start(1.2f,2.8f));
        PreviewSelection.Rect r=s.end(1.2f,2.8f);
        assertEquals(1,r.left); assertEquals(2,r.top); assertEquals(2,r.right); assertEquals(3,r.bottom);
    }
    @Test public void cancelAndNonfiniteDataFailClosed() {
        PreviewSelection s=new PreviewSelection(4,4,4,4);
        assertFalse(s.start(Float.NaN,1)); assertTrue(s.start(1,1)); s.cancel(); assertNull(s.end(2,2));
        assertTrue(s.start(1,1)); assertFalse(s.move(Float.POSITIVE_INFINITY,2)); assertNull(s.current());
    }
}
