package com.paodao.safeprobe;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineSampleVersionAuditTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private String hash(byte[] bytes) throws Exception {
        StringBuilder b=new StringBuilder(); for (byte v:MessageDigest.getInstance("SHA-256").digest(bytes)) b.append(String.format(java.util.Locale.ROOT,"%02x",v&255)); return b.toString();
    }
    private int run(String content,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path manifest=temp.getRoot().toPath().resolve("versions.tsv"); Files.write(manifest,content.getBytes(StandardCharsets.UTF_8));
        return OfflineSampleVersionAudit.run(new String[]{manifest.toString(),temp.getRoot().toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void checksContentChangesAndMissingWithoutImageDecoding() throws Exception {
        byte[] a={1,2,3},b={4,5,6}; Files.write(temp.getRoot().toPath().resolve("12F.jpg"),a);
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("12F.jpg\t"+hash(a)+"\n",out,err)); assertTrue(out.toString("UTF-8").contains("字节与清单一致"));
        Files.write(temp.getRoot().toPath().resolve("12F.jpg"),b); out.reset();
        assertEquals(1,run("12F.jpg\t"+hash(a)+"\n",out,err)); assertTrue(out.toString("UTF-8").contains("内容与清单不同"));
        Files.delete(temp.getRoot().toPath().resolve("12F.jpg")); out.reset();
        assertEquals(1,run("12F.jpg\t"+hash(a)+"\n",out,err)); assertTrue(out.toString("UTF-8").contains("缺失"));
    }
    @Test public void rejectsBadManifestAndDoesNotEmitPartialSuccess() throws Exception {
        byte[] a={1}; Files.write(temp.getRoot().toPath().resolve("A.jpg"),a);
        for (String config:new String[]{"A.jpg\t"+hash(a)+"\nA.jpg\t"+hash(a)+"\n", "../A.jpg\t"+hash(a)+"\n", "A.jpg\txyz\n", "#empty\n"}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(config,out,err)); assertEquals(0,out.size()); assertTrue(err.size()>0);
        }
    }
    @Test public void limitsInputFilesAndCounts() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        Files.write(temp.getRoot().toPath().resolve("A.jpg"),new byte[8*1024*1024+1]);
        assertEquals(2,run("A.jpg\t"+hash(new byte[0])+"\n",out,err)); assertEquals(0,out.size());
        StringBuilder config=new StringBuilder(); for (int i=0;i<33;i++) config.append("i").append(i).append(".jpg\t").append(hash(new byte[0])).append('\n');
        assertEquals(2,run(config.toString(),out,err)); assertEquals(0,out.size());
    }
    @Test public void extraImageNamesAreReportedButNotReadAndOtherFilesIgnored() throws Exception {
        byte[] a={1}; Files.write(temp.getRoot().toPath().resolve("A.jpg"),a);
        Files.write(temp.getRoot().toPath().resolve("notes.txt"),new byte[]{2});
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        String manifest="A.jpg\t"+hash(a)+"\n";
        assertEquals(0,run(manifest,out,err)); out.reset();
        Files.write(temp.getRoot().toPath().resolve("NEW.PNG"),new byte[8*1024*1024+1]);
        assertEquals(1,run(manifest,out,err)); assertTrue(out.toString("UTF-8").contains("清单外图片条目数=1"));
        assertFalse(out.toString("UTF-8").contains("NEW.PNG"));
    }
    @Test public void excessiveDirectoryEntriesAbortWithoutPartialResults() throws Exception {
        byte[] a={1}; Files.write(temp.getRoot().toPath().resolve("A.jpg"),a);
        for (int i=0;i<512;i++) Files.createFile(temp.getRoot().toPath().resolve("other"+i));
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("A.jpg\t"+hash(a)+"\n",out,err)); assertEquals(0,out.size());
        assertTrue(err.toString("UTF-8").contains("目录条目"));
    }

}
