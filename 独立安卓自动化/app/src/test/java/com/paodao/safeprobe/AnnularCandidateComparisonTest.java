package com.paodao.safeprobe;

import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnnularCandidateComparisonTest {
    private static int[] frame(int seed) { Random r=new Random(seed); int[] p=new int[1280*579]; for(int i=0;i<p.length;i++) p[i]=0xff000000|r.nextInt(1<<24); return p; }
    @Test public void returnsAllCandidatesInInsertionOrderWithoutRanking() {
        int[] a=frame(1),b=frame(2),target=frame(3);
        AnnularCorrelation.Result expectedA=AnnularMapReference.create(a,1280,579).compare(target,1280,579);
        AnnularCorrelation.Result expectedB=AnnularMapReference.create(b,1280,579).compare(target,1280,579);
        AnnularCandidateComparison bank=new AnnularCandidateComparison(); bank.add(a,1280,579," A "); bank.add(b,1280,579,"");
        java.util.Arrays.fill(a,0xff000000); List<AnnularCandidateComparison.Observation> results=bank.compare(target,1280,579);
        assertEquals(2,results.size()); assertEquals(1,results.get(0).index); assertEquals(2,results.get(1).index);
        assertEquals("A",results.get(0).note); assertEquals("",results.get(1).note);
        assertEquals(expectedA.score,results.get(0).result.score,0); assertEquals(expectedB.score,results.get(1).result.score,0);
        try { results.clear(); fail(); } catch (UnsupportedOperationException expected) { }
        bank.clear(); assertEquals(0,bank.size()); assertEquals("A",results.get(0).note);
    }
    @Test public void duplicateSourceAndBadInputsNeverPartiallyChangeBank() {
        int[] a=frame(4),b=frame(5),target=frame(6); AnnularCandidateComparison bank=new AnnularCandidateComparison();
        try { bank.compare(target,1280,579); fail(); } catch (IllegalArgumentException expected) { }
        bank.add(a,1280,579,"one");
        try { bank.add(a.clone(),1280,579,"repeat"); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("重复")); }
        for (String note:new String[]{null,"bad\nline",new String(new char[41]).replace('\0','x')}) {
            try { bank.add(b,1280,579,note); fail(); } catch (IllegalArgumentException expected) { } assertEquals(1,bank.size());
        }
        try { bank.add(b,579,1280,""); fail(); } catch (IllegalArgumentException expected) { } assertEquals(1,bank.size());
        bank.add(b,1280,579,"two");
        for (int[] source:new int[][]{a,b}) try { bank.compare(source,1280,579); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        assertEquals(2,bank.size()); assertEquals(2,bank.compare(target,1280,579).size());
    }
    @Test public void refusesAnyCandidateWithDuplicateCropInsteadOfPartialResults() {
        int[] a=frame(7),b=frame(8),target=b.clone(); target[0]=0xff123456;
        AnnularCandidateComparison bank=new AnnularCandidateComparison(); bank.add(a,1280,579,""); bank.add(b,1280,579,"");
        try { bank.compare(target,1280,579); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("局部")); }
        assertEquals(2,bank.size());
    }
    @Test public void fourReferenceCapAndUnavailableAreReportedWithoutFalseScore() {
        int[] flat=new int[1280*579]; java.util.Arrays.fill(flat,0xff666666); AnnularCandidateComparison bank=new AnnularCandidateComparison();
        bank.add(flat,1280,579,"flat"); for(int i=10;i<13;i++) bank.add(frame(i),1280,579,"candidate");
        try { bank.add(frame(13),1280,579,""); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("最多4")); }
        List<AnnularCandidateComparison.Observation> results=bank.compare(frame(14),1280,579);
        assertEquals(4,results.size()); assertFalse(results.get(0).result.available); assertTrue(Double.isNaN(results.get(0).result.score));
    }
    @Test public void identicalReferenceCropIsRejectedEvenWhenOtherPixelsDiffer() {
        int[] a=frame(25),sameCrop=a.clone(); sameCrop[0]^=1;
        AnnularCandidateComparison bank=new AnnularCandidateComparison(); bank.add(a,1280,579,"first");
        try { bank.add(sameCrop,1280,579,"duplicate crop"); fail(); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("局部完全相同")); }
        assertEquals(1,bank.size()); assertEquals("first",bank.noteAt(0));
        int[] changed=a.clone(); changed[(115-64)*1280+(166-64)]^=1;
        bank.add(changed,1280,579,"different crop"); assertEquals(2,bank.size());
    }

}
