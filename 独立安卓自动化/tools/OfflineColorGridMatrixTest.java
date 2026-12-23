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

public class OfflineColorGridMatrixTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private void image(String name,int w,int h,int color) throws Exception {
        BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) b.setRGB(x,y,color);
        assertTrue(ImageIO.write(b,"png",temp.getRoot().toPath().resolve(name).toFile()));
    }
    private int run(String text,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path file=temp.getRoot().toPath().resolve("matrix.tsv"); Files.write(file,text.getBytes(StandardCharsets.UTF_8));
        return OfflineColorGridMatrix.run(new String[]{file.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void eachUnorderedPairAppearsOnceAndIdenticalPixelsAreSkipped() throws Exception {
        image("red.png",4,4,0xff0000); image("blue.png",4,4,0x0000ff); image("copy.png",4,4,0xff0000);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("R\t0\t0\t4\t4\t1\nI\ta\tred.png\nI\tb\tblue.png\nI\tc\tcopy.png\n",out,err));
        String result=out.toString("UTF-8");
        assertTrue(result.contains("a / b：整体=0.0000")); assertTrue(result.contains("a / c：完整像素重复"));
        assertTrue(result.contains("b / c：整体=0.0000")); assertFalse(result.contains("b / a"));
        assertTrue(result.contains("比较=2对；完整像素重复=1对")); assertTrue(result.contains("不能证明独立、未见"));
    }
    @Test public void rejectsBadInputsWithoutPartialOutput() throws Exception {
        image("red.png",4,4,0xff0000); image("small.png",3,4,0x0000ff);
        String[] invalid={"R\t0\t0\t4\t4\t1\nI\ta\tred.png\nI\tb\tsmall.png\n",
                "R\t0\t0\t4\t4\t1\nI\ta\tred.png\nI\ta\tred.png\n",
                "R\t0\t0\t4\t4\t1\nI\ta\tred.png\nI\tb\tmissing.png\n",
                "R\t0\t0\t1\t4\t1\nI\ta\tred.png\nI\tb\tred.png\n"};
        for (String input:invalid) { ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(input,out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0); }
    }
    @Test public void enforcesImageCountBeforeProducingOutput() throws Exception {
        StringBuilder input=new StringBuilder("R\t0\t0\t4\t4\t1\n");
        for (int i=0;i<17;i++) input.append("I\ta").append(i).append("\timg.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(input.toString(),out,err)); assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("最多16张"));
    }
    @Test public void pairwiseNumericsAgreeWithSingleImageProbe() throws Exception {
        image("a.png",4,4,0xff0000); image("b.png",4,4,0x0000ff);
        ByteArrayOutputStream matrix=new ByteArrayOutputStream(),single=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("R\t0\t0\t4\t4\t1\nI\ta\ta.png\nI\tb\tb.png\n",matrix,err));
        Path dir=temp.getRoot().toPath();
        assertEquals(0,OfflineColorGridProbe.run(new String[]{dir.resolve("a.png").toString(),dir.resolve("b.png").toString(),"0","0","4","4","1"},
                new PrintStream(single,true,"UTF-8"),new PrintStream(err,true,"UTF-8")));
        String first=single.toString("UTF-8").split("\n")[0]; assertTrue(matrix.toString("UTF-8").contains(first));
    }
    @Test public void identityWorkBoundIsCheckedBeforeOutput() throws Exception {
        image("a.png",1000,1000,0xff0000); StringBuilder input=new StringBuilder("R\t0\t0\t1000\t1000\t4\n");
        for (int i=0;i<11;i++) input.append("I\ta").append(i).append("\ta.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(input.toString(),out,err)); assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("比较量超限"));
    }

}
