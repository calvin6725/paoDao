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

public class OfflineGradientProbeTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private String image(String name,boolean flat) throws Exception {
        Path p=temp.getRoot().toPath().resolve(name); BufferedImage b=new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB);
        for (int y=0;y<8;y++) for (int x=0;x<8;x++) { int v=flat?50:x*10; b.setRGB(x,y,(v<<16)|(v<<8)|v); }
        assertTrue(ImageIO.write(b,"png",p.toFile())); return p.toString();
    }
    @Test public void reportsFlatAsUnavailableAndRejectsIdenticalImages() throws Exception {
        String a=image("ramp.png",false),b=image("flat.png",true),c=image("copy.png",false);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,OfflineGradientProbe.run(new String[]{a,b,"0","0","8","8","1"},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8")));
        assertTrue(out.toString("UTF-8").contains("左上=不可用（无梯度）")); assertTrue(out.toString("UTF-8").contains("不判断地点"));
        assertTrue(out.toString("UTF-8").contains("左上 梯度支持（来源/对照）：非零 4/4、0/4；平均幅度 20.0000/0.0000"));
        assertTrue(out.toString("UTF-8").contains("非零或幅度不证明纹理可靠"));
        out.reset(); err.reset(); assertEquals(2,OfflineGradientProbe.run(new String[]{a,c,"0","0","8","8","1"},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8")));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("完整像素相同"));
    }
}
