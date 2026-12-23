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

public class OfflineLandmarkBatchTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private Path image(String name,int width,int height,boolean flat) throws Exception {
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        if (!flat) { image.setRGB(0,0,0xffffff); image.setRGB(1,0,0x888888); image.setRGB(0,1,0x333333); }
        Path path=temp.getRoot().toPath().resolve(name); ImageIO.write(image,"png",path.toFile()); return path;
    }
    private Path config(String text) throws Exception {
        Path path=temp.getRoot().toPath().resolve("对照.tsv"); Files.write(path,text.getBytes(StandardCharsets.UTF_8)); return path;
    }
    private int run(Path cfg,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        return OfflineLandmarkBatch.run(new String[]{cfg.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void batchReportsScoresAndUnavailableWithoutClassifyingImages() throws Exception {
        image("来源.png",3,3,false); Path target=image("对照.png",3,3,false); image("空白.png",3,3,true);
        BufferedImage changed=ImageIO.read(target.toFile()); changed.setRGB(2,2,0x111111); ImageIO.write(changed,"png",target.toFile());
        Path cfg=config("S\t来源.png\nR\t标记\t0\t0\t2\t2\t0\nV\t图片甲\t对照.png\nV\t图片乙\t空白.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(cfg,out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("图片=图片甲；选区=标记；最高相关=1.0000"));
        assertTrue(text.contains("图片=图片乙；选区=标记；无可用分数"));
        assertTrue(text.contains("指纹可能碰撞或漏掉修改后的副本")); assertTrue(text.contains("高分不证明同地点"));
        assertFalse(text.contains("对照.png")); assertFalse(text.contains("正确率="));
    }
    @Test public void duplicateIdsAndMalformedCoordinatesFailBeforeResults() throws Exception {
        image("source.png",3,3,false);
        String header="S\tsource.png\nR\tr\t0\t0\t2\t2\t0\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        Path cfg=config(header+"V\tA\tsource.png\nV\tA\tsource.png\n");
        assertEquals(2,run(cfg,out,err)); assertTrue(err.toString("UTF-8").contains("图片编号重复")); assertEquals(0,out.size());
        err.reset(); cfg=config("S\tsource.png\nR\tr\t0\t0\t2\t2\t-1\nV\tA\tsource.png\n");
        assertEquals(2,run(cfg,out,err)); assertTrue(err.toString("UTF-8").contains("坐标或偏移无效"));
    }
    @Test public void totalWorkBoundIsCheckedBeforeComparisons() throws Exception {
        image("source.png",500,500,false);
        StringBuilder cfg=new StringBuilder("S\tsource.png\nR\tr\t100\t100\t180\t180\t8\n");
        for (int i=0;i<30;i++) cfg.append("V\t").append(i).append("\tsource.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(config(cfg.toString()),out,err));
        assertTrue(err.toString("UTF-8").contains("批次计算量超限")); assertEquals(0,out.size());
    }
    @Test public void wrongSizedImageStopsAndWarnsEarlierOutputIsPartial() throws Exception {
        image("source.png",3,3,false); Path good=image("good.png",3,3,false); image("bad.png",4,3,false);
        BufferedImage changed=ImageIO.read(good.toFile()); changed.setRGB(2,2,0x111111); ImageIO.write(changed,"png",good.toFile());
        Path cfg=config("S\tsource.png\nR\tr\t0\t0\t2\t2\t0\nV\tgood\tgood.png\nV\tbad\tbad.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(cfg,out,err)); assertTrue(out.toString("UTF-8").contains("图片=good"));
        assertTrue(err.toString("UTF-8").contains("之前输出仅为部分结果"));
        assertFalse(out.toString("UTF-8").contains("跨图片的选区原始记录"));
    }
    @Test public void sourceAndDuplicatePixelsAreSkippedButModifiedCopiesAreNotProvenIndependent() throws Exception {
        image("source.png",3,3,false); Path modified=image("modified.png",3,3,false);
        BufferedImage changed=ImageIO.read(modified.toFile()); changed.setRGB(2,2,0x111111); ImageIO.write(changed,"png",modified.toFile());
        Path copy=temp.getRoot().toPath().resolve("copy.png"); Files.copy(modified,copy);
        Path cfg=config("S\tsource.png\nR\tr\t0\t0\t2\t2\t0\nV\tsource\tsource.png\nV\tmodified\tmodified.png\nV\tcopy\tcopy.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(cfg,out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("图片=source；跳过：疑似来源图"));
        assertTrue(text.contains("图片=modified；选区=r；最高相关=1.0000"));
        assertTrue(text.contains("图片=copy；跳过：疑似重复对照图"));
        assertTrue(text.contains("疑似来源图跳过=1；疑似重复对照图跳过=1"));
        assertTrue(text.contains("漏掉修改后的副本"));
    }
    @Test public void onlyCompleteNonoverlappingRegionsProduceMultiregionRawData() throws Exception {
        BufferedImage source=new BufferedImage(5,2,BufferedImage.TYPE_INT_RGB);
        int[] values={0xffffff,0x777777,0xff3333,0x3333ff,0,0x111111,0xaaaaaa,0x00ff00,0xffffff,0};
        source.setRGB(0,0,5,2,values,0,5);
        Path a=temp.getRoot().toPath().resolve("a.png"),b=temp.getRoot().toPath().resolve("b.png"),flat=temp.getRoot().toPath().resolve("flat.png");
        ImageIO.write(source,"png",a.toFile());
        source.setRGB(4,0,0x222222); ImageIO.write(source,"png",b.toFile());
        source.setRGB(2,0,0); source.setRGB(3,0,0); source.setRGB(2,1,0); source.setRGB(3,1,0);
        ImageIO.write(source,"png",flat.toFile());
        String header="S\ta.png\nR\tleft\t0\t0\t2\t2\t0\nR\tright\t2\t0\t4\t2\t0\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(config(header+"V\tgood\tb.png\nV\tflat\tflat.png\n"),out,err));
        String text=out.toString("UTF-8");
        assertTrue(text.contains("图片=good；多区域原始数据：最低相关=1.0000；横向偏移范围=0到0；纵向偏移范围=0到0；不是地点判断"));
        assertTrue(text.contains("图片=flat；多区域原始数据不足"));
        out.reset();
        String overlap="S\ta.png\nR\tleft\t0\t0\t2\t2\t0\nR\tmiddle\t1\t0\t3\t2\t0\nV\tgood\tb.png\n";
        assertEquals(0,run(config(overlap),out,err));
        assertTrue(out.toString("UTF-8").contains("图片=good；多区域原始数据不足"));
        assertFalse(out.toString("UTF-8").contains("多区域原始数据：最低相关"));
    }
    @Test public void reportsEachShiftAndBoundaryWithoutTreatingItAsSceneEvidence() throws Exception {
        int w=14,h=9; BufferedImage source=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        BufferedImage target=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB); java.util.Random rng=new java.util.Random(917);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) { source.setRGB(x,y,rng.nextInt(0x1000000)); target.setRGB(x,y,rng.nextInt(0x1000000)); }
        for (int row=0;row<3;row++) for (int col=0;col<3;col++) target.setRGB(3+1+col,3+row,source.getRGB(3+col,3+row));
        Path a=temp.getRoot().toPath().resolve("a.png"),b=temp.getRoot().toPath().resolve("b.png");
        ImageIO.write(source,"png",a.toFile()); ImageIO.write(target,"png",b.toFile());
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(config("S\ta.png\nR\tr\t3\t3\t6\t6\t1\nV\timg\tb.png\n"),out,err));
        String text=out.toString("UTF-8");
        assertTrue(text.contains("最高相关=1.0000；有效位置=9；偏移=(1,0)；最高分位于搜索边界"));
        assertTrue(text.contains("不证明真实位移"));
        out.reset();
        assertEquals(0,run(config("S\ta.png\nR\tr\t3\t3\t6\t6\t2\nV\timg\tb.png\n"),out,err));
        assertTrue(out.toString("UTF-8").contains("偏移=(1,0)；最高分位于搜索范围内"));
        out.reset();
        assertEquals(0,run(config("S\ta.png\nR\tr\t3\t3\t6\t6\t0\nV\timg\tb.png\n"),out,err));
        assertTrue(out.toString("UTF-8").contains("偏移=(0,0)；未搜索偏移"));
    }
    @Test public void imageEdgeAlsoBoundsTheSearch() throws Exception {
        int w=8,h=8; BufferedImage source=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        BufferedImage target=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB); java.util.Random rng=new java.util.Random(722);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) { int pixel=rng.nextInt(0x1000000); source.setRGB(x,y,pixel); target.setRGB(x,y,pixel); }
        target.setRGB(7,7,0x123456);
        ImageIO.write(source,"png",temp.getRoot().toPath().resolve("a.png").toFile());
        ImageIO.write(target,"png",temp.getRoot().toPath().resolve("b.png").toFile());
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(config("S\ta.png\nR\tr\t0\t0\t3\t3\t2\nV\timg\tb.png\n"),out,err));
        assertTrue(out.toString("UTF-8").contains("偏移=(0,0)；最高分位于搜索边界"));
    }

    @Test public void perRegionSummaryUsesOnlyProcessedImagesAndDoesNotCountMissingScores() throws Exception {
        BufferedImage source=new BufferedImage(5,2,BufferedImage.TYPE_INT_RGB);
        int[] values={0xffffff,0x777777,0xff3333,0x3333ff,0,0x111111,0xaaaaaa,0x00ff00,0xffffff,0};
        source.setRGB(0,0,5,2,values,0,5);
        Path a=temp.getRoot().toPath().resolve("a.png"),b=temp.getRoot().toPath().resolve("b.png"),flat=temp.getRoot().toPath().resolve("flat.png");
        ImageIO.write(source,"png",a.toFile()); source.setRGB(4,0,0x222222); ImageIO.write(source,"png",b.toFile());
        source.setRGB(2,0,0); source.setRGB(3,0,0); source.setRGB(2,1,0); source.setRGB(3,1,0); ImageIO.write(source,"png",flat.toFile());
        Files.copy(b,temp.getRoot().toPath().resolve("copy.png"));
        String cfg="S\ta.png\nR\tleft\t0\t0\t2\t2\t0\nR\tright\t2\t0\t4\t2\t0\nV\tsource\ta.png\nV\tgood\tb.png\nV\tcopy\tcopy.png\nV\tflat\tflat.png\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(config(cfg),out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("选区=left；有分数=2/2；相关范围=1.0000到1.0000；最高分位于搜索边界=0次"));
        assertTrue(text.contains("选区=right；有分数=1/2；相关范围=1.0000到1.0000；最高分位于搜索边界=0次"));
        assertTrue(text.contains("疑似来源图跳过=1；疑似重复对照图跳过=1"));
        assertFalse(text.contains("准确率="));
    }
    @Test public void allMissingRegionReportsNoScoreRange() throws Exception {
        image("a.png",3,3,true); Path target=image("b.png",3,3,true);
        BufferedImage changed=ImageIO.read(target.toFile()); changed.setRGB(2,2,0x111111); ImageIO.write(changed,"png",target.toFile());
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(config("S\ta.png\nR\tr\t0\t0\t2\t2\t0\nV\tb\tb.png\n"),out,err));
        assertTrue(out.toString("UTF-8").contains("选区=r；有分数=0/1；无可用分数范围"));
    }

}
