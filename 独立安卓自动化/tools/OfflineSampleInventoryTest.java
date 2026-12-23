package com.paodao.safeprobe;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class OfflineSampleInventoryTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private int run(String config,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path p=temp.getRoot().toPath().resolve("samples.tsv");
        Files.write(p,config.getBytes(StandardCharsets.UTF_8));
        return OfflineSampleInventory.run(new String[]{p.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void knownSessionIsCountedOnceAndUnknownNeverBecomesSession() throws Exception {
        String data="1\tA\tone\n1B\tA\ttwo\n1C\tA\t?\n12\tC\tsame\n12B\tC\tsame\n12C\tC\tsame\n8\tB\t?\n8B\tB\t?\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(data,out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("分组=A；图片=3；记录的对局编号数=2；对局未知的图片=1"));
        assertTrue(text.contains("分组=C；图片=3；记录的对局编号数=1；对局未知的图片=0"));
        assertTrue(text.contains("分组=B；图片=2；记录的对局编号数=0；对局未知的图片=2"));
        assertTrue(text.contains("不同分组不自动视为不同地点")); assertTrue(text.contains("不同编号也不能证明独立"));
    }
    @Test public void duplicateImageAndInvalidRecordsFailBeforeAnyOutput() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("a\tA\t?\na\tB\t?\n",out,err)); assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("图片编号重复"));
        err.reset(); assertEquals(2,run("a\tA\t?\ninvalid\tB\n",out,err)); assertEquals(0,out.size());
        err.reset(); assertEquals(2,run("a\t?\t?\n",out,err)); assertEquals(0,out.size());
        err.reset(); assertEquals(2,run("# comment\n",out,err)); assertEquals(0,out.size());
    }
    @Test public void boundsRowsAndBytes() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        StringBuilder data=new StringBuilder(); for (int i=0;i<501;i++) data.append("a").append(i).append("\tA\t?\n");
        assertEquals(2,run(data.toString(),out,err)); assertTrue(err.toString("UTF-8").contains("500")); assertEquals(0,out.size());
        err.reset(); data.setLength(0); for (int i=0;i<66000;i++) data.append('x');
        assertEquals(2,run(data.toString(),out,err)); assertTrue(err.toString("UTF-8").contains("过大")); assertEquals(0,out.size());
    }
}
