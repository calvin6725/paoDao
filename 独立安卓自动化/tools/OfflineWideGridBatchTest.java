package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineWideGridBatchTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private void images() throws Exception {
        BufferedImage a=new BufferedImage(20,20,BufferedImage.TYPE_INT_RGB),b=new BufferedImage(20,20,BufferedImage.TYPE_INT_RGB);
        Random random=new Random(1); for (int y=0;y<20;y++) for (int x=0;x<20;x++) { int c=random.nextInt(0x1000000); a.setRGB(x,y,c); b.setRGB(x,y,c); }
        b.setRGB(19,19,0xabcdef); assertTrue(ImageIO.write(a,"png",temp.getRoot().toPath().resolve("a.png").toFile()));
        assertTrue(ImageIO.write(b,"png",temp.getRoot().toPath().resolve("b.png").toFile()));
    }
    private int run(String content,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path p=temp.getRoot().toPath().resolve("grid.tsv"); Files.write(p,content.getBytes(StandardCharsets.UTF_8));
        return OfflineWideGridBatch.run(new String[]{p.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void reportsEachPatchSeparatelyWithoutClassification() throws Exception {
        images(); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String c="S\ta.png\nP\t4\t2\nR\tA\t3\t3\t7\t7\nR\tB\t10\t10\t14\t14\nV\ttarget\tb.png\n";
        assertEquals(0,run(c,out,err)); String s=out.toString("UTF-8");
        assertTrue(s.contains("图片=target；选区=A；相关=1.0000；偏移=(0,0)"));
        assertTrue(s.contains("图片=target；选区=B；相关=1.0000；偏移=(0,0)"));
        assertTrue(s.contains("未采样位置可能更高")); assertTrue(s.contains("不证明地点"));
    }
    @Test public void invalidDuplicateOrMismatchedInputFailsBeforeOutput() throws Exception {
        images(); String[] invalid={"S\ta.png\nP\t4\t2\nR\tA\t3\t3\t7\t7\nV\tx\ta.png\n",
                "S\ta.png\nP\t4\t3\nR\tA\t3\t3\t7\t7\nV\tx\tb.png\n",
                "S\ta.png\nP\t4\t2\nR\tA\t3\t3\t7\t7\nR\tA\t8\t8\t12\t12\nV\tx\tb.png\n",
                "S\ta.png\nP\t4\t2\nR\tA\t3\t3\t70\t7\nV\tx\tb.png\n"};
        for (String c:invalid) { ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(c,out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0); }
    }
    @Test public void conservativeWorkCapRejectsBeforeComputing() throws Exception {
        images(); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("S\ta.png\nP\t128\t1\nR\tA\t1\t1\t19\t19\nV\tx\tb.png\n",out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("计算量超限"));
    }
}
