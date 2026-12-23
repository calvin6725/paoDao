package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineAnnularBatchTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private Path image(String name,int seed,boolean flat) throws Exception {
        BufferedImage im=new BufferedImage(1280,579,BufferedImage.TYPE_INT_RGB); Random random=new Random(seed);
        for(int y=0;y<579;y++) for(int x=0;x<1280;x++) im.setRGB(x,y,flat ? 0x777777 : random.nextInt(0x1000000));
        Path p=temp.getRoot().toPath().resolve(name); assertTrue(ImageIO.write(im,"png",p.toFile())); return p;
    }
    private static int run(String[] args,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        return OfflineAnnularBatch.run(args,new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void reportsAllReferencesInOrderAndExplicitlyReportsTargetFailure() throws Exception {
        Path a=image("a.png",1,false),b=image("b.png",2,false),target=image("target.png",3,false);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(new String[]{a.toString(),b.toString(),"--",target.toString(),a.toString(),temp.getRoot()+"/missing.png",target.toString()},out,err));
        String s=out.toString("UTF-8"); assertTrue(s.contains("1\t1\tok\t")); assertTrue(s.contains("1\t2\tok\t"));
        assertTrue(s.contains("2\t-\terror\t")); assertTrue(s.contains("3\t-\terror\t")); assertTrue(s.contains("4\t-\terror\t"));
        assertFalse(s.contains("2\t1\t")); assertFalse(s.contains("3\t1\t")); assertFalse(s.contains(target.toString()));
        assertTrue(err.toString("UTF-8").contains("对照图2未完成：疑似某候选来源画面"));
        assertTrue(err.toString("UTF-8").contains("对照图4未完成：疑似重复对照画面"));
    }
    @Test public void invalidReferencesAbortBeforeAnyRowsAndNoArgumentsAreRejected() throws Exception {
        Path a=image("a.png",4,false); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(new String[]{a.toString(),a.toString(),"--",a.toString()},out,err)); assertEquals(0,out.size());
        assertTrue(err.toString("UTF-8").contains("参考图2")); err.reset();
        assertEquals(2,run(new String[]{a.toString(),"--",a.toString()},out,err)); assertEquals(0,out.size());
        assertEquals(2,run(null,out,err));
    }
    @Test public void unavailableReferenceIsNotReportedAsAnErrorOrZeroScore() throws Exception {
        Path a=image("flat.png",5,true),b=image("b.png",6,false),target=image("target.png",7,false);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(new String[]{a.toString(),b.toString(),"--",target.toString()},out,err));
        assertTrue(out.toString("UTF-8").contains("1\t1\tunavailable\t-\t-\t-\t")); assertEquals(0,err.size());
    }
    @Test public void duplicateAfterFailedTargetIsStillExplicitlyRejected() throws Exception {
        Path a=image("a.png",10,false),b=image("b.png",11,false);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(new String[]{a.toString(),b.toString(),"--",a.toString(),a.toString()},out,err));
        assertTrue(out.toString("UTF-8").contains("1\t-\terror\t"));
        assertTrue(out.toString("UTF-8").contains("2\t-\terror\t"));
        assertTrue(err.toString("UTF-8").contains("对照图2未完成：疑似重复对照画面"));
    }
    @Test public void duplicateReferenceCropAbortsBeforeAnyRows() throws Exception {
        Path a=image("a.png",12,false); BufferedImage img=ImageIO.read(a.toFile()); img.setRGB(0,0,img.getRGB(0,0)^1);
        Path b=temp.getRoot().toPath().resolve("different.png"); assertTrue(ImageIO.write(img,"png",b.toFile()));
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(new String[]{a.toString(),b.toString(),"--",a.toString()},out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("局部完全相同"));
    }

}
