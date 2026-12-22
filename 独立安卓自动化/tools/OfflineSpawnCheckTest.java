package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineSpawnCheckTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private Path image(String name,int w,int h,int first,int second) throws Exception {
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,first); if (w>1) image.setRGB(1,0,second);
        Path p=temp.getRoot().toPath().resolve(name); ImageIO.write(image,"png",p.toFile()); return p;
    }
    private Path config(String contents) throws Exception {
        Path p=temp.getRoot().toPath().resolve("batch.tsv"); Files.write(p,contents.getBytes(StandardCharsets.UTF_8)); return p;
    }
    @Test public void excludesSourceAndDuplicateButCountsDistinctPositiveAndNegative() throws Exception {
        image("source.png",2,2,0xffffff,0); image("positive.png",2,2,0xffffff,0xff0000); image("negative.png",2,2,0,0x00ff00);
        Path cfg=config("T\tA\tsource.png\t0\t0\t1\t1\nV\tA\tsource.png\nV\tA\tpositive.png\nV\tA\tpositive.png\nV\t<none>\tnegative.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
        String text=out.toString("UTF-8");
        assertTrue(text.contains("已记录=2，来源重叠跳过=1，重复跳过=1"));
        assertTrue(text.contains("正确场景=1，正确排除=1")); assertTrue(text.contains("不能代表实际识别率"));
    }
    @Test public void refusesDifferentDimensionsAndUnknownLabels() throws Exception {
        image("source.png",2,2,0xffffff,0); image("other.png",3,2,0,0);
        Path cfg=config("T\tA\tsource.png\t0\t0\t1\t1\nV\tA\tother.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
        cfg=config("T\tA\tsource.png\t0\t0\t1\t1\nV\tB\tother.png\n");
        assertEquals(2,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
    }
}
