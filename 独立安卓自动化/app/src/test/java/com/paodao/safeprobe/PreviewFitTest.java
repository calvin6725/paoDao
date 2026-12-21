package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class PreviewFitTest {
    @Test public void fitsLandscapeAndCenters() {
        PreviewFit p=PreviewFit.calculate(400,200,200,200);
        assertEquals(0.5f,p.scale,0.0001f); assertEquals(0f,p.x,0.0001f); assertEquals(50f,p.y,0.0001f);
    }
    @Test public void fitsPortraitAndCenters() {
        PreviewFit p=PreviewFit.calculate(100,200,200,100);
        assertEquals(0.5f,p.scale,0.0001f); assertEquals(75f,p.x,0.0001f); assertEquals(0f,p.y,0.0001f);
    }
    @Test public void rejectsEmptyDimensions() {
        try { PreviewFit.calculate(0,1,1,1); fail(); } catch (IllegalArgumentException expected) { }
        try { PreviewFit.calculate(1,1,0,1); fail(); } catch (IllegalArgumentException expected) { }
    }
}
