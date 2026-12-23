package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineAnnularIntakeTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private Path image(String name,int width,int height,int color,boolean transparent) throws Exception {
        BufferedImage img=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) img.setRGB(x,y,color);
        if (transparent) img.setRGB(0,0,0x00334455);
        Path p=temp.getRoot().toPath().resolve(name); assertTrue(ImageIO.write(img,"png",p.toFile())); return p;
    }
    private int run(String[] args,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        return OfflineAnnularIntake.run(args,new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void snapshotIsCompatibleWithVersionAuditAndDetectsChangedFile() throws Exception {
        Path a=image("12G.png",1280,579,0xff123456,false),b=image("13B.png",1280,579,0xff654321,false);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(new String[]{a.toString(),b.toString()},out,err));
        String snapshot=out.toString("UTF-8"); assertTrue(snapshot.contains("12G.png\t")); assertTrue(snapshot.contains("13B.png\t"));
        assertFalse(snapshot.contains(temp.getRoot().toString()));
        Path manifest=temp.getRoot().toPath().resolve("versions.tsv"); Files.write(manifest,out.toByteArray());
        ByteArrayOutputStream audit=new ByteArrayOutputStream();
        assertEquals(0,OfflineSampleVersionAudit.run(new String[]{manifest.toString(),temp.getRoot().toString()},new PrintStream(audit),new PrintStream(err)));
        Files.write(a,new byte[]{1,2,3}); audit.reset();
        assertEquals(1,OfflineSampleVersionAudit.run(new String[]{manifest.toString(),temp.getRoot().toString()},new PrintStream(audit),new PrintStream(err)));
    }
    @Test public void wrongSizeAndTransparencyAbortWithoutPartialSnapshot() throws Exception {
        Path a=image("a.png",1280,579,0xff112233,false),small=image("small.png",20,20,0xff445566,false);
        Path alpha=image("alpha.png",1280,579,0xff112233,true);
        for (Path bad:new Path[]{small,alpha}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(new String[]{a.toString(),bad.toString()},out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0);
        }
    }
    @Test public void repeatedNamesAndIdenticalBytesAreRejectedAndExtraImagesAreNotOpened() throws Exception {
        Path a=image("a.png",1280,579,0xff112233,false),b=temp.getRoot().toPath().resolve("b.png"); Files.copy(a,b);
        Files.write(temp.getRoot().toPath().resolve("12F.jpg"),new byte[]{1,2,3});
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(new String[]{a.toString()},out,err)); assertFalse(out.toString("UTF-8").contains("12F"));
        for(String[] args:new String[][]{{a.toString(),a.toString()},{a.toString(),b.toString()}}) {
            out.reset(); assertEquals(2,run(args,out,err)); assertEquals(0,out.size());
        }
    }
    @Test public void rejectsUnsupportedNamesMissingFilesOrMultipleDirectories() throws Exception {
        Path a=image("a.png",1280,579,0xff112233,false),other=Files.createDirectory(temp.getRoot().toPath().resolve("other"));
        Path b=other.resolve("b.png"); Files.copy(a,b);
        for(String[] args:new String[][]{null,new String[0],{a.toString(),b.toString()},{temp.getRoot()+"/missing.png"},{temp.getRoot()+"/bad name.png"}}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(args,out,err)); assertEquals(0,out.size());
        }
    }
    @Test public void fileLimitsAndInvalidBytesFailBeforeAnyOutput() throws Exception {
        Path a=image("a.png",1280,579,0xff123456,false),big=temp.getRoot().toPath().resolve("big.jpg"),invalid=temp.getRoot().toPath().resolve("invalid.jpg");
        Files.write(big,new byte[8*1024*1024+1]); Files.write(invalid,new byte[]{1,2,3});
        for (Path bad:new Path[]{big,invalid}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(new String[]{a.toString(),bad.toString()},out,err)); assertEquals(0,out.size());
        }
        String[] tooMany=new String[21]; java.util.Arrays.fill(tooMany,a.toString());
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(tooMany,out,err)); assertEquals(0,out.size());
    }
    @Test public void refusesSymbolicLinkRatherThanFollowingIt() throws Exception {
        Path a=image("a.png",1280,579,0xff123456,false),link=temp.getRoot().toPath().resolve("link.png");
        try { Files.createSymbolicLink(link,a); } catch (UnsupportedOperationException | java.io.IOException | SecurityException ex) { org.junit.Assume.assumeNoException(ex); }
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(new String[]{link.toString()},out,err)); assertEquals(0,out.size());
    }

}
