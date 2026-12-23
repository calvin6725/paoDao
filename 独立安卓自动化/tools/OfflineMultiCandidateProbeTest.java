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

public class OfflineMultiCandidateProbeTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private Path path(String name) { return temp.getRoot().toPath().resolve(name); }
    private void image(String name,int w,int h,int seed) throws Exception {
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB); Random random=new Random(seed);
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) img.setRGB(x,y,random.nextInt(0x1000000));
        ImageIO.write(img,"png",path(name).toFile());
    }
    private int run(String config,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Files.write(path("cfg.tsv"),config.getBytes(StandardCharsets.UTF_8));
        return OfflineMultiCandidateProbe.run(new String[]{path("cfg.tsv").toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    private String candidate(String id,String file) { return "C\t"+id+"\t"+file+"\t0\t0\t3\t3\t4\t0\t7\t3\n"; }
    @Test public void shows_each_candidate_without_picking_a_scene_and_skips_source_or_duplicate() throws Exception {
        image("a.png",10,5,1); image("b.png",10,5,2); image("target.png",10,5,3); Files.copy(path("target.png"),path("copy.png"));
        String cfg=candidate("A","a.png")+candidate("B","b.png")+"P\t0\t1\nV\tsource\ta.png\nV\ttarget\ttarget.png\nV\tcopy\tcopy.png\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(cfg,out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("图片=target；候选=A；第一块=")); assertTrue(text.contains("图片=target；候选=B；第一块="));
        assertTrue(text.contains("图片=source；跳过：疑似某候选来源图")); assertTrue(text.contains("图片=copy；跳过：疑似重复对照图"));
        assertTrue(text.contains("已处理=1；疑似来源跳过=1；疑似重复跳过=1")); assertTrue(text.contains("不选胜者、不设阈值"));
        assertFalse(text.contains("target.png")); assertFalse(text.contains("识别结果="));
    }
    @Test public void rejects_duplicate_sources_or_ids_before_printing_results() throws Exception {
        image("a.png",10,5,1); image("b.png",10,5,2); Files.copy(path("a.png"),path("copy.png"));
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String[] bad={candidate("A","a.png")+candidate("B","copy.png"),candidate("A","a.png")+candidate("A","b.png")};
        for (String prefix:bad) { err.reset(); assertEquals(2,run(prefix+"P\t0\t1\nV\tt\tb.png\n",out,err)); assertEquals(0,out.size()); }
    }
    @Test public void rejects_invalid_geometry_and_conservatively_limits_work() throws Exception {
        image("a.png",500,500,1); image("b.png",500,500,2);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String c1="C\tA\ta.png\t100\t100\t140\t140\t200\t100\t240\t140\n",c2="C\tB\tb.png\t100\t100\t140\t140\t200\t100\t240\t140\n";
        assertEquals(2,run(c1+c2+"P\t128\t1\nV\tt\ta.png\n",out,err)); assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("工作量"));
        err.reset(); assertEquals(2,run("C\tA\ta.png\t0\t0\t4\t4\t3\t0\t7\t4\n"+c2+"P\t0\t1\nV\tt\ta.png\n",out,err)); assertEquals(0,out.size());
    }
    @Test public void later_read_error_marks_earlier_output_as_partial() throws Exception {
        image("a.png",10,5,1); image("b.png",10,5,2); image("target.png",10,5,3); image("wrong.png",11,5,4);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        int result=run(candidate("A","a.png")+candidate("B","b.png")+"P\t0\t1\nV\tt\ttarget.png\nV\tbad\twrong.png\n",out,err);
        assertEquals(2,result); assertTrue(out.toString("UTF-8").contains("图片=t；候选=A"));
        assertFalse(out.toString("UTF-8").contains("已处理=")); assertTrue(err.toString("UTF-8").contains("之前输出只是部分结果"));
    }
    @Test public void optional_color_distribution_is_independent_of_landmark_score() throws Exception {
        image("a.png",10,5,1); image("b.png",10,5,2); image("target.png",10,5,3);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String prefix=candidate("A","a.png")+candidate("B","b.png")+"P\t0\t1\n";
        assertEquals(0,run(prefix+"H\t1\t1\t9\t5\t2\nV\tt\ttarget.png\n",out,err));
        String text=out.toString("UTF-8");
        assertTrue(text.contains("图片=t；候选=A；颜色分布交集=")); assertTrue(text.contains("图片=t；候选=B；颜色分布交集="));
        assertTrue(text.contains("采样=8；不代表地点")); assertTrue(text.contains("颜色统计忽略空间布局"));
        out.reset(); assertEquals(0,run(prefix+"V\tt\ttarget.png\n",out,err)); assertFalse(out.toString("UTF-8").contains("颜色分布交集="));
        out.reset(); err.reset(); assertEquals(2,run(prefix+"H\t0\t0\t99\t5\t1\nV\tt\ttarget.png\n",out,err)); assertEquals(0,out.size());
        err.reset(); assertEquals(2,run(prefix+"H\t0\t0\t9\t5\t1\nH\t0\t0\t9\t5\t1\nV\tt\ttarget.png\n",out,err)); assertEquals(0,out.size());
    }

}
