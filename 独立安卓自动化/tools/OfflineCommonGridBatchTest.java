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

public class OfflineCommonGridBatchTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private void images() throws Exception {
        BufferedImage a=new BufferedImage(20,20,BufferedImage.TYPE_INT_RGB),b=new BufferedImage(20,20,BufferedImage.TYPE_INT_RGB);
        Random random=new Random(1); for (int y=0;y<20;y++) for (int x=0;x<20;x++) { int c=random.nextInt(0x1000000); a.setRGB(x,y,c); b.setRGB(x,y,c); }
        b.setRGB(19,19,0xabcdef); assertTrue(ImageIO.write(a,"png",temp.getRoot().toPath().resolve("a.png").toFile()));
        assertTrue(ImageIO.write(b,"png",temp.getRoot().toPath().resolve("b.png").toFile()));
    }
    private int run(String content,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path p=temp.getRoot().toPath().resolve("common.tsv"); Files.write(p,content.getBytes(StandardCharsets.UTF_8));
        return OfflineCommonGridBatch.run(new String[]{p.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void reportsEachGroupSeparatelyWithoutClassification() throws Exception {
        images(); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String c="S\ta.png\nP\t4\t2\nG\tA\t3\t3\t7\t7\t10\t3\t14\t7\nG\tB\t3\t10\t7\t14\t10\t10\t14\t14\nV\ttarget\tb.png\n";
        assertEquals(0,run(c,out,err)); String s=out.toString("UTF-8");
        assertTrue(s.contains("图片=target；组=A；第一块=1.0000；第二块=1.0000；最低=1.0000；偏移=(0,0)"));
        assertTrue(s.contains("图片=target；组=B；第一块=1.0000；第二块=1.0000；最低=1.0000；偏移=(0,0)"));
        assertTrue(s.contains("未采样位置可能更高")); assertTrue(s.contains("不证明地点"));
    }
    @Test public void invalidDuplicateOrOverlappingInputFailsBeforeOutput() throws Exception {
        images(); String[] invalid={"S\ta.png\nP\t4\t2\nG\tA\t3\t3\t7\t7\t10\t3\t14\t7\nV\tx\ta.png\n",
                "S\ta.png\nP\t4\t3\nG\tA\t3\t3\t7\t7\t10\t3\t14\t7\nV\tx\tb.png\n",
                "S\ta.png\nP\t4\t2\nG\tA\t3\t3\t7\t7\t6\t3\t9\t7\nV\tx\tb.png\n"};
        for (String c:invalid) { ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(c,out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0); }
    }
    @Test public void conservativeWorkCapRejectsBeforeComputing() throws Exception {
        images(); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("S\ta.png\nP\t128\t1\nG\tA\t1\t1\t9\t9\t10\t10\t19\t19\nV\tx\tb.png\n",out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("计算量超限"));
    }
    @Test public void groupOutputMatchesExistingSinglePairProbe() throws Exception {
        images(); Path dir=temp.getRoot().toPath(); ByteArrayOutputStream batch=new ByteArrayOutputStream(),single=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("S\ta.png\nP\t4\t2\nG\tA\t3\t3\t7\t7\t10\t3\t14\t7\nV\tx\tb.png\n",batch,err));
        assertEquals(0,OfflineCommonShiftProbe.run(new String[]{dir.resolve("a.png").toString(),dir.resolve("b.png").toString(),
                "3","3","7","7","10","3","14","7","4","2"},new PrintStream(single,true,"UTF-8"),new PrintStream(err,true,"UTF-8")));
        assertTrue(batch.toString("UTF-8").contains("第一块=1.0000；第二块=1.0000；最低=1.0000；偏移=(0,0)"));
        assertTrue(single.toString("UTF-8").contains("偏移=(0,0)；第一块=1.0000；第二块=1.0000；最低=1.0000"));
    }

    @Test public void supportsThreeAndFourRegionsAndRejectsAnyOverlap() throws Exception {
        images(); ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String prefix="S\ta.png\nP\t4\t2\nG\tA\t3\t3\t7\t7\t10\t3\t14\t7\t3\t10\t7\t14";
        assertEquals(0,run(prefix+"\nV\tx\tb.png\n",out,err));
        assertTrue(out.toString("UTF-8").contains("第三块=1.0000；最低=1.0000"));
        out.reset(); err.reset();
        assertEquals(0,run(prefix+"\t10\t10\t14\t14\nV\tx\tb.png\n",out,err));
        assertTrue(out.toString("UTF-8").contains("第四块=1.0000；最低=1.0000"));
        out.reset(); err.reset();
        assertEquals(2,run(prefix+"\t6\t10\t9\t14\nV\tx\tb.png\n",out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("不能重叠"));
    }

    @Test public void fourRegionBatchMatchesAndroidCoreForTheSamePixels() throws Exception {
        images(); Path dir=temp.getRoot().toPath();
        OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(dir.resolve("a.png")),target=OfflineLandmarkProbe.read(dir.resolve("b.png"));
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(source.pixels,source.width,source.height);
        int[][] rects={{3,3,7,7},{10,3,14,7},{3,10,7,14},{10,10,14,14}}; LandmarkGroup group=new LandmarkGroup();
        for (int[] r:rects) { int[] crop=new int[16]; for (int row=0;row<4;row++) System.arraycopy(source.pixels,(r[1]+row)*source.width+r[0],crop,row*4,4);
            group.add(new LandmarkPatch(crop,4,4,source.width,source.height,r[0],r[1],key)); }
        LandmarkCommonShift.Result expected=LandmarkCommonShift.compare(group,target.pixels,target.width,target.height,4,2);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("S\ta.png\nP\t4\t2\nG\tA\t3\t3\t7\t7\t10\t3\t14\t7\t3\t10\t7\t14\t10\t10\t14\t14\nV\tx\tb.png\n",out,err));
        String text=out.toString("UTF-8");
        assertTrue(text.contains(String.format(java.util.Locale.ROOT,"最低=%.4f；偏移=(%d,%d)；有效=%d/%d",expected.minimum,expected.dx,expected.dy,expected.scored,expected.sampled)));
        for (int k=0;k<4;k++) assertEquals(1,expected.scoreAt(k),0.000001);
    }

}
