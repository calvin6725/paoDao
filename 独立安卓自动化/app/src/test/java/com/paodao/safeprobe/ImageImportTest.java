package com.paodao.safeprobe;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class ImageImportTest {
    private static void expect(ImageImport.Reason reason,InputStream stream,int limit) throws Exception {
        try { ImageImport.readBounded(stream,limit); fail(); }
        catch (ImageImport.Failure error) { assertEquals(reason,error.reason); }
    }
    @Test public void acceptsExactByteLimitAndDoesNotCloseCallerStream() throws Exception {
        final boolean[] closed={false};
        byte[] bytes=new byte[8193]; Arrays.fill(bytes,(byte)7);
        InputStream stream=new ByteArrayInputStream(bytes) { @Override public void close() { closed[0]=true; } };
        assertArrayEquals(bytes,ImageImport.readBounded(stream,8193)); assertFalse(closed[0]);
        expect(ImageImport.Reason.TOO_LARGE,new ByteArrayInputStream(bytes),8192);
    }
    @Test public void rejectsNullAndEmptyAndBoundsBadLimit() throws Exception {
        expect(ImageImport.Reason.NO_STREAM,null,8);
        expect(ImageImport.Reason.EMPTY,new ByteArrayInputStream(new byte[0]),8);
        try { ImageImport.readBounded(new ByteArrayInputStream(new byte[]{1}),0); fail(); } catch (IllegalArgumentException expected) { }
        try { ImageImport.readBounded(new ByteArrayInputStream(new byte[]{1}),8*1024*1024+1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void toleratesOccasionalZeroReadsButStopsAStalledProvider() throws Exception {
        InputStream sometimes=new InputStream() {
            int calls;
            @Override public int read() { return -1; }
            @Override public int read(byte[] b,int off,int len) { calls++; if (calls<=2) return 0; if (calls==3) { b[off]=42; return 1; } return -1; }
        };
        assertArrayEquals(new byte[]{42},ImageImport.readBounded(sometimes,16));
        InputStream stalled=new InputStream() {
            @Override public int read() { return -1; }
            @Override public int read(byte[] b,int off,int len) { return 0; }
        };
        expect(ImageImport.Reason.STALLED,stalled,16);
    }
    @Test public void interruptIsReportedAndFlagRemainsSet() throws Exception {
        try {
            Thread.currentThread().interrupt();
            expect(ImageImport.Reason.INTERRUPTED,new ByteArrayInputStream(new byte[]{1}),16);
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }
    @Test public void messagesNeverExposeProviderExceptionTextOrPath() {
        String secret="content://private/person/secret.jpg";
        assertFalse(ImageImport.message(new IOException(secret)).contains(secret));
        assertFalse(ImageImport.message(new SecurityException(secret)).contains(secret));
        assertFalse(ImageImport.message(new RuntimeException(secret)).contains(secret));
        for (ImageImport.Reason reason:ImageImport.Reason.values()) {
            String text=ImageImport.message(new ImageImport.Failure(reason));
            assertFalse(text.isEmpty()); assertFalse(text.contains(secret));
        }
        assertTrue(ImageImport.message(new ImageImport.Failure(ImageImport.Reason.DIMENSIONS)).contains("200万"));
        assertTrue(ImageImport.message(new ImageImport.Failure(ImageImport.Reason.TOO_LARGE)).contains("8 MiB"));
    }
    @Test public void providerExceptionsRemainClassifiableWithoutLeakingDetails() {
        InputStream broken=new InputStream() { @Override public int read() throws IOException { throw new IOException("private/path"); } };
        try { ImageImport.readBounded(broken,16); fail(); }
        catch (IOException expected) { assertFalse(ImageImport.message(expected).contains("private/path")); }
    }
}
