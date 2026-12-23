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

public class OfflineSplitCheckTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private int run(String inventory,String split,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path a=temp.getRoot().toPath().resolve("inventory.tsv"),b=temp.getRoot().toPath().resolve("split.tsv");
        Files.write(a,inventory.getBytes(StandardCharsets.UTF_8)); Files.write(b,split.getBytes(StandardCharsets.UTF_8));
        return OfflineSplitCheck.run(new String[]{a.toString(),b.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    private int runUsage(String inventory,String split,String usage,ByteArrayOutputStream out,ByteArrayOutputStream err) throws Exception {
        Path root=temp.getRoot().toPath(),a=root.resolve("inventory.tsv"),b=root.resolve("split.tsv"),c=root.resolve("usage.tsv");
        Files.write(a,inventory.getBytes(StandardCharsets.UTF_8)); Files.write(b,split.getBytes(StandardCharsets.UTF_8));
        Files.write(c,usage.getBytes(StandardCharsets.UTF_8));
        return OfflineSplitCheck.run(new String[]{a.toString(),b.toString(),c.toString()},new PrintStream(out,true,"UTF-8"),new PrintStream(err,true,"UTF-8"));
    }
    @Test public void allowsKnownDifferentSessionsAndExplicitExclusionsWithoutClaimingEvidence() throws Exception {
        String inventory="a\tA\t1\nb\tA\t2\nc\tB\t?\nd\tB\t?\ne\tC\t1\n";
        String split="a\treference\nb\tvalidation\nc\texclude\nd\texclude\ne\treference\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(inventory,split,out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("参考=2；验证=1；排除=2")); assertTrue(text.contains("不检查选区和阈值是否看过验证图"));
        assertTrue(text.contains("不约束其他实验")); assertTrue(text.contains("不证明准确率"));
    }
    @Test public void sameSessionAcrossGroupsCannotAppearOnBothSides() throws Exception {
        String inventory="a\tA\tmatch\nb\tB\tmatch\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run(inventory,"a\treference\nb\tvalidation\n",out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("同一对局不能"));
    }
    @Test public void unknownSessionsCannotBeAssignedToEitherSide() throws Exception {
        String inventory="a\tA\t1\nb\tA\t2\nc\tA\t?\n";
        for (String role:new String[]{"reference","validation"}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(inventory,"a\treference\nb\tvalidation\nc\t"+role+"\n",out,err));
            assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("对局未知"));
        }
    }
    @Test public void invalidAndIncompleteAssignmentsFailBeforeAnyOutput() throws Exception {
        String inventory="a\tA\t1\nb\tA\t2\n";
        String[] bad={"a\treference\n", "a\treference\nb\tvalidation\na\texclude\n", "a\treference\nb\tvalidation\nc\texclude\n", "a\twrong\nb\tvalidation\n", "a\treference\nb\texclude\n"};
        for (String split:bad) { ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,run(inventory,split,out,err)); assertEquals(0,out.size()); }
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("a\tA\t1\na\tB\t2\n","a\treference\n",out,err)); assertEquals(0,out.size());
    }
    @Test public void limitsAndMalformedInputAreRejected() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        StringBuilder big=new StringBuilder(); for (int i=0;i<501;i++) big.append("a").append(i).append("\tA\t1\n");
        assertEquals(2,run(big.toString(),"",out,err)); assertEquals(0,out.size());
        assertEquals(2,run("a\tA\t1\nb\tA\t2\n","a reference\n",out,err)); assertEquals(0,out.size());
    }
    @Test public void reportsEachGroupsCoverageAndRecordedSessionCounts() throws Exception {
        String inventory="a\tA\tmatch1\nb\tA\tmatch1\nc\tA\tmatch2\nd\tB\tmatch3\ne\tC\tmatch4\nf\tD\t?\n";
        String split="a\treference\nb\treference\nc\tvalidation\nd\tvalidation\ne\treference\nf\texclude\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run(inventory,split,out,err)); String text=out.toString("UTF-8");
        assertTrue(text.contains("分组=A；参考=2（记录对局=1）；验证=1（记录对局=1）；排除=0；参考和验证均有记录"));
        assertTrue(text.contains("分组=B；参考=0（记录对局=0）；验证=1（记录对局=1）；排除=0；缺参考"));
        assertTrue(text.contains("分组=C；参考=1（记录对局=1）；验证=0（记录对局=0）；排除=0；缺验证"));
        assertTrue(text.contains("分组=D；参考=0（记录对局=0）；验证=0（记录对局=0）；排除=1；参考和验证均缺"));
        assertTrue(text.contains("不证明图片未见、标注正确或可以评估"));
    }
    @Test public void coverageIsNeverPrintedForInvalidAssignments() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(2,run("a\tA\t1\nb\tB\t1\n","a\treference\nb\tvalidation\n",out,err));
        assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("同一对局"));
    }

    @Test public void selfReportedUsageMustCoverEveryImageAndValidationSession() throws Exception {
        String inventory="a\tA\t1\nb\tA\t2\nc\tA\t2\nd\tB\t?\n";
        String split="a\treference\nb\tvalidation\nc\texclude\nd\texclude\n";
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,runUsage(inventory,split,"a\tused\nb\tnot_used\nc\tnot_used\nd\tunknown\n",out,err));
        assertTrue(out.toString("UTF-8").contains("not_used 只是人工声明"));
        for (String state:new String[]{"used","unknown"}) {
            out.reset(); err.reset();
            assertEquals(2,runUsage(inventory,split,"a\tused\nb\tnot_used\nc\t"+state+"\nd\tunknown\n",out,err));
            assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("验证对局"));
        }
    }
    @Test public void usageRejectsInvalidMissingDuplicateAndUnknownIds() throws Exception {
        String inventory="a\tA\t1\nb\tA\t2\n", split="a\treference\nb\tvalidation\n";
        String[] bad={"a\tused\n", "a\tused\nb\tnot_used\nb\tnot_used\n", "a\tused\nb\tnot_used\nc\tused\n", "a\tused\nb\tunused\n", "a\tused\nb\tused\n"};
        for (String usage:bad) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,runUsage(inventory,split,usage,out,err)); assertEquals(0,out.size());
        }
    }
    @Test public void legacyTwoFileModeExplicitlyWarnsUsageWasNotChecked() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("a\tA\t1\nb\tA\t2\n","a\treference\nb\tvalidation\n",out,err));
        assertTrue(out.toString("UTF-8").contains("未提供使用记录"));
    }

    @Test public void unknownSessionInValidationGroupCannotConcealPriorUse() throws Exception {
        String inv="a\tA\t1\nb\tA\t2\nc\tA\t?\nd\tB\t?\n";
        String split="a\treference\nb\tvalidation\nc\texclude\nd\texclude\n";
        for (String state:new String[]{"used","unknown"}) {
            ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
            assertEquals(2,runUsage(inv,split,"a\tused\nb\tnot_used\nc\t"+state+"\nd\tunknown\n",out,err));
            assertEquals(0,out.size()); assertTrue(err.toString("UTF-8").contains("验证地点有对局未知"));
        }
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,runUsage(inv,split,"a\tused\nb\tnot_used\nc\tnot_used\nd\tunknown\n",out,err));
        assertTrue(out.toString("UTF-8").contains("其他分组的未知对局也可能相关"));
        assertTrue(out.toString("UTF-8").contains("not_used 只是人工声明"));
    }
    @Test public void withoutUsageStillWarnsEvenWithUnknownSessionInValidationGroup() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream(),err=new ByteArrayOutputStream();
        assertEquals(0,run("a\tA\t1\nb\tA\t2\nc\tA\t?\n", "a\treference\nb\tvalidation\nc\texclude\n",out,err));
        assertTrue(out.toString("UTF-8").contains("未提供使用记录"));
        assertTrue(out.toString("UTF-8").contains("其他分组的未知对局也可能相关"));
    }

}
