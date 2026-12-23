package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineColorGridProbeTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private String image(String name,int w,int h,int color) throws Exception {
        Path p=temp.getRoot().toPath().resolve(name); BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) b.setRGB(x,y,color);
        assertTrue(ImageIO.write(b,"png",p.toFile())); return p.toString();
    }
    private int run(String[] args,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        return OfflineColorGridProbe.run(args,new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void outputsFourRawCellsAndNoAutomaticDecision() throws Exception {
        String a=image("a.png",4,4,0xff0000),b=image("b.png",4,4,0x0000ff);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(new String[]{a,b,"0","0","4","4","1"},out,err));
        assertTrue(out.toString("UTF-8").contains("整体=0.0000；左上=0.0000；右上=0.0000；左下=0.0000；右下=0.0000"));
        assertTrue(out.toString("UTF-8").contains("不得用于动作"));
    }
    @Test public void rejectsIdenticalPixelsOrMismatchedSizesWithoutPartialOutput() throws Exception {
        String a=image("a.png",4,4,0xff0000),copy=image("copy.png",4,4,0xff0000),different=image("b.png",3,4,0x0000ff);
        for (String other:new String[]{copy,different}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(new String[]{a,other,"0","0","4","4","1"},out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0);
        }
    }
}
