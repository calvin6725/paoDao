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

public class OfflineDuplicateImageAuditTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private void image(String name,int w,int h,int color) throws Exception {
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) img.setRGB(x,y,color);
        assertTrue(ImageIO.write(img,"png",temp.getRoot().toPath().resolve(name).toFile()));
    }
    private int run(String text,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path file=temp.getRoot().toPath().resolve("list.tsv"); Files.write(file,text.getBytes(StandardCharsets.UTF_8));
        return OfflineDuplicateImageAudit.run(new String[]{file.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void detectsExactPixelsEvenWhenFilenameDiffers() throws Exception {
        image("a.png",2,3,0xff112233); image("copy.png",2,3,0xff112233); image("other.png",2,3,0xff112234);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(1,run("a\treference\ta.png\nb\tvalidation\tcopy.png\nc\tvalidation\tother.png\n",out,err));
        String result=out.toString("UTF-8"); assertTrue(result.contains("a = b")); assertFalse(result.contains("a = c"));
        assertTrue(result.contains("不代表独立、未见")); assertEquals(0,err.size());
    }
    @Test public void dimensionsAndOnePixelDifferenceAreNotExactDuplicates() throws Exception {
        image("a.png",2,3,0xff123456); image("b.png",3,2,0xff123456); image("c.png",2,3,0xff123457);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("a\treference\ta.png\nb\tvalidation\tb.png\nc\tvalidation\tc.png\n",out,err));
        assertTrue(out.toString("UTF-8").contains("未发现完整像素完全相同"));
    }
    @Test public void malformedMissingOrUnsupportedInputsHaveNoPartialResult() throws Exception {
        image("a.png",2,2,0xffffffff); Files.write(temp.getRoot().toPath().resolve("bad.png"),new byte[]{1,2,3});
        String[] bad={"a\treference\ta.png\nb\tvalidation\tmissing.png\n", "a\treference\ta.png\nb\tvalidation\tbad.png\n",
                "a\treference\ta.png\na\tvalidation\ta.png\n", "a\tother\ta.png\n", "a\treference\ta.png\n"};
        for (String text:bad) { ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(text,out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0); }
    }
    @Test public void oversizedImageIsRejectedBeforeDecoding() throws Exception {
        image("a.png",1,1,0xff000000); image("wide.png",4097,1,0xff000000);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("a\treference\ta.png\nb\tvalidation\twide.png\n",out,err)); assertEquals(0,out.size());
        assertTrue(err.toString("UTF-8").contains("尺寸"));
    }
    @Test public void boundedFileCountAndFileSizeRejectBeforeReporting() throws Exception {
        image("a.png",1,1,0xff010203);
        StringBuilder list=new StringBuilder("a\treference\ta.png\n");
        for (int i=0;i<32;i++) list.append("v").append(i).append("\tvalidation\ta.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(list.toString(),out,err)); assertEquals(0,out.size());
        assertTrue(err.toString("UTF-8").contains("最多32张"));
        Files.write(temp.getRoot().toPath().resolve("large.bin"),new byte[8*1024*1024+1]);
        out.reset(); err.reset();
        assertEquals(2,run("a\treference\ta.png\nb\tvalidation\tlarge.bin\n",out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("超过8 MiB"));
    }

    @Test public void crossSetWorkLimitIsCheckedBeforePrinting() throws Exception {
        image("large.png",1000,1000,0xff112233);
        StringBuilder list=new StringBuilder();
        for (int i=0;i<6;i++) list.append("r").append(i).append("\treference\tlarge.png\n");
        for (int i=0;i<6;i++) list.append("v").append(i).append("\tvalidation\tlarge.png\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(list.toString(),out,err)); assertEquals(0,out.size());
        assertTrue(err.toString("UTF-8").contains("比较量超限"));
    }

}
