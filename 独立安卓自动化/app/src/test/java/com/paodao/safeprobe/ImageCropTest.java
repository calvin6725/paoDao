package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ImageCropTest {
    @Test public void cropCopiesCorrectRowsAndDoesNotAliasSource() {
        int[] frame={1,2,3,4,5,6,7,8,9,10,11,12};
        ImageCrop.Result r=ImageCrop.crop(frame,4,3,"1","1","3","3");
        assertEquals(2,r.width); assertEquals(2,r.height); assertArrayEquals(new int[]{6,7,10,11},r.pixels);
        frame[5]=0; assertEquals(6,r.pixels[0]); r.pixels[1]=0; assertEquals(7,frame[6]);
    }
    @Test public void exactBoundsAndSinglePixelAreValid() {
        assertArrayEquals(new int[]{1,2,3,4},ImageCrop.crop(new int[]{1,2,3,4},2,2,"0","0","2","2").pixels);
        assertArrayEquals(new int[]{4},ImageCrop.crop(new int[]{1,2,3,4},2,2,"1","1","2","2").pixels);
    }
    @Test public void invalidOrOversizedRectanglesAreRejected() {
        for (String[] v:new String[][]{{"","0","1","1"},{"-1","0","1","1"},{"0","0","3","1"},
                {"1","0","1","1"},{"0","0","1","3"},{"0","0","999999","1"}}) {
            try { ImageCrop.crop(new int[4],2,2,v[0],v[1],v[2],v[3]); fail(); } catch (IllegalArgumentException expected) { }
        }
        try { ImageCrop.crop(new int[500*500],500,500,"0","0","500","500"); fail(); } catch (IllegalArgumentException expected) { }
        try { ImageCrop.crop(new int[3],2,2,"0","0","1","1"); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void croppedTemplateCanBeMatchedInOriginal() {
        int w=0xffffffff,b=0xff000000; int[] f={b,w,b,b,b,b};
        ImageCrop.Result c=ImageCrop.crop(f,3,2,"1","0","2","1");
        TemplateMatcher.Result r=TemplateMatcher.find(f,3,2,c.pixels,c.width,c.height,0,0,3,2,0,1,100,10000,100);
        assertEquals(TemplateMatcher.Status.MATCH,r.status); assertEquals(1,r.x); assertEquals(0,r.y);
    }
}
