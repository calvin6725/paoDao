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
    @Test public void optionalSearchAreaCanFindShiftedTemplateWithinBoundaries() throws Exception {
        image("source.png",4,2,0xffffff,0);
        image("shifted.png",4,2,0,0xffffff);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        Path cfg=config("T\tA\tsource.png\t0\t0\t2\t1\nV\tA\tshifted.png\n");
        assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
        assertTrue(out.toString("UTF-8").contains("漏报=1"));
        out.reset();
        cfg=config("T\tA\tsource.png\t0\t0\t2\t1\t0\t0\t4\t1\nV\tA\tshifted.png\n");
        assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
        assertTrue(out.toString("UTF-8").contains("正确场景=1"));
    }
    @Test public void rejectsInvalidOrTooSmallSearchWindow() throws Exception {
        image("source.png",4,2,0xffffff,0); image("other.png",4,2,0,0xffffff);
        Path cfg=config("T\tA\tsource.png\t0\t0\t2\t1\t0\t0\t1\t1\nV\tA\tother.png\n");
        assertEquals(2,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(new ByteArrayOutputStream()),new PrintStream(new ByteArrayOutputStream())));
    }
    @Test public void oversizedSearchIsInconclusiveNeverAClaimedMiss() throws Exception {
        image("source.png",1000,1000,0xffffff,0);
        image("other.png",1000,1000,0,0xffffff);
        Path cfg=config("T\tA\tsource.png\t0\t0\t100\t100\t0\t0\t1000\t1000\nV\tA\tother.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(new ByteArrayOutputStream())));
        assertTrue(out.toString("UTF-8").contains("INVALID_OR_EXPIRED"));
        assertTrue(out.toString("UTF-8").contains("漏报=0，未判定=1"));
    }
    @Test public void unlabeledImagesReportObservationsButNeverAffectAccuracyCounts() throws Exception {
        image("source.png",2,2,0xffffff,0); image("unknown.png",2,2,0xffffff,0xff0000);
        image("negative.png",2,2,0,0x00ff00);
        Path cfg=config("T\tA\tsource.png\t0\t0\t1\t1\nV\t<unlabeled>\tunknown.png\nV\t<none>\tnegative.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
        String text=out.toString("UTF-8");
        assertTrue(text.contains("第1张未标注；结果=OBSERVED_SINGLE_CANDIDATE；候选=A"));
        assertTrue(text.contains("不计入正确/错误统计"));
        assertTrue(text.contains("已记录=1，来源重叠跳过=0，重复跳过=0，未标注仅观察=1"));
        assertTrue(text.contains("正确场景=0，正确排除=1"));
        cfg=config("T\t<unlabeled>\tsource.png\t0\t0\t1\t1\nV\tA\tunknown.png\n");
        assertEquals(2,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
    }
    @Test public void contradictoryLabelsForIdenticalPixelsAreExcludedInAnyOrder() throws Exception {
        image("sourceA.png",3,2,0xffffff,0); image("sourceB.png",3,2,0xff0000,0);
        image("same1.png",3,2,0xffffff,0x00ff00); image("same2.png",3,2,0xffffff,0x00ff00);
        image("independent.png",3,2,0,0xffff00);
        String prefix="T\tA\tsourceA.png\t0\t0\t1\t1\nT\tB\tsourceB.png\t0\t0\t1\t1\n";
        String[] variants={"V\tA\tsame1.png\nV\tB\tsame2.png\n", "V\tB\tsame2.png\nV\tA\tsame1.png\n", "V\t<none>\tsame1.png\nV\tA\tsame2.png\n"};
        for (String conflict:variants) {
            Path cfg=config(prefix+conflict+"V\t<unlabeled>\tsame1.png\nV\t<none>\tindependent.png\n");
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(err)));
            String text=out.toString("UTF-8");
            assertTrue(text.contains("标签冲突跳过=3")); assertTrue(text.contains("已记录=1"));
            assertTrue(text.contains("正确场景=0，正确排除=1")); assertFalse(text.contains("人工标注=A；"));
        }
    }
    @Test public void unlabeledDuplicateAloneDoesNotCreateAConflictingIdentity() throws Exception {
        image("source.png",2,2,0xffffff,0); image("other.png",2,2,0xffffff,0xff0000);
        Path cfg=config("T\tA\tsource.png\t0\t0\t1\t1\nV\tA\tother.png\nV\t<unlabeled>\tother.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        assertEquals(0,OfflineSpawnCheck.run(new String[]{cfg.toString(),"100"},new PrintStream(out),new PrintStream(new ByteArrayOutputStream())));
        assertTrue(out.toString("UTF-8").contains("标签冲突跳过=0"));
        assertTrue(out.toString("UTF-8").contains("正确场景=1"));
    }
}
