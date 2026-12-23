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

public class OfflineAnnularProbeTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    @Test public void reportsRawScoreAndRefusesDuplicateImage() throws Exception {
        BufferedImage a=new BufferedImage(80,80,BufferedImage.TYPE_INT_RGB),b=new BufferedImage(80,80,BufferedImage.TYPE_INT_RGB);
        Random random=new Random(20); for (int y=0;y<80;y++) for (int x=0;x<80;x++) { int v=random.nextInt(0x1000000); a.setRGB(x,y,v); b.setRGB(x,y,v); }
        b.setRGB(0,0,0x123456); Path p=temp.getRoot().toPath().resolve("a.png"),q=temp.getRoot().toPath().resolve("b.png");
        assertTrue(ImageIO.write(a,"png",p.toFile())); assertTrue(ImageIO.write(b,"png",q.toFile()));
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,OfflineAnnularProbe.run(new String[]{p.toString(),q.toString(),"40","40","8","20","2","2"},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8")));
        assertTrue(out.toString("UTF-8").contains("环形相关=1.0000；偏移=(0,0)")); assertTrue(out.toString("UTF-8").contains("不判断地点"));
        out.reset(); assertEquals(2,OfflineAnnularProbe.run(new String[]{p.toString(),p.toString(),"40","40","8","20","2","2"},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8")));
        assertEquals(0,out.size());
    }
}
