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

public class OfflineCommonShiftBatchTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private Path path(String name) { return temp.getRoot().toPath().resolve(name); }
    private void image(String name,int width,int height,boolean textured,int marker) throws Exception {
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        if (textured) { image.setRGB(0,0,0xffffff); image.setRGB(1,0,0x777777); image.setRGB(0,1,0x111111); image.setRGB(3,0,0xeeeeee); image.setRGB(4,0,0x555555); image.setRGB(3,1,0x222222); }
        image.setRGB(width-1,height-1,marker); ImageIO.write(image,"png",path(name).toFile());
    }
    private int run(String cfg,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path config=path("cfg.tsv"); Files.write(config,cfg.getBytes(StandardCharsets.UTF_8));
        return OfflineCommonShiftBatch.run(new String[]{config.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    private String header() { return "S\ta.png\nR\t0\t0\t2\t2\nR\t3\t0\t5\t2\nP\t0\t1\n"; }
    @Test public void reportsRawScoresAndSkipsSourceAndDuplicatePixels() throws Exception {
        image("a.png",6,3,true,0); image("b.png",6,3,true,0x111111); Files.copy(path("b.png"),path("copy.png")); image("flat.png",6,3,false,0x222222);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(header()+"V\tsource\ta.png\nV\tb\tb.png\nV\tcopy\tcopy.png\nV\tflat\tflat.png\n",out,err));
        String text=out.toString("UTF-8"); assertTrue(text.contains("图片=source；跳过：疑似来源图"));
        assertTrue(text.contains("图片=b；第一块=1.0000；第二块=1.0000；最低=1.0000；共同偏移=(0,0)"));
        assertTrue(text.contains("图片=copy；跳过：疑似重复对照图")); assertTrue(text.contains("图片=flat；无共同可用分数"));
        assertTrue(text.contains("已处理=2；疑似来源跳过=1；疑似重复跳过=1"));
        assertTrue(text.contains("不做分类或准确率统计")); assertFalse(text.contains("b.png"));
    }
    @Test public void invalidConfigurationFailsBeforeResults() throws Exception {
        image("a.png",6,3,true,0); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String[] bad={ header()+"V\tx\ta.png\nV\tx\ta.png\n", "S\ta.png\nR\t0\t0\t2\t2\nR\t1\t0\t4\t2\nP\t0\t1\nV\tx\ta.png\n", header()+"P\t0\t1\nV\tx\ta.png\n", "S\ta.png\nR\t0\t0\t2\t2\nR\t3\t0\t5\t2\nP\t5\t2\nV\tx\ta.png\n"};
        for (String cfg:bad) { err.reset(); assertEquals(2,run(cfg,out,err)); assertEquals(0,out.size()); }
    }
    @Test public void workLimitIsConservativeAndPreflighted() throws Exception {
        image("large.png",500,500,true,0);
        String cfg="S\tlarge.png\nR\t100\t100\t140\t140\nR\t200\t100\t240\t140\nP\t128\t1\nV\tx\tlarge.png\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(cfg,out,err)); assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("工作量"));
    }
    @Test public void laterReadFailureNeverLooksLikeCompletedBatch() throws Exception {
        image("a.png",6,3,true,0); image("b.png",6,3,true,0x111111); image("wrong.png",7,3,true,0x222222);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(header()+"V\tb\tb.png\nV\twrong\twrong.png\n",out,err));
        assertTrue(out.toString("UTF-8").contains("图片=b；第一块")); assertFalse(out.toString("UTF-8").contains("已处理="));
        assertTrue(err.toString("UTF-8").contains("之前输出只是部分结果"));
    }
}
