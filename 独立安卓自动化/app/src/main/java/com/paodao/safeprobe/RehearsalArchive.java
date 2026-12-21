package com.paodao.safeprobe;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Unencrypted, bounded backup of annotations for exactly one route snapshot. No device execution. */
public final class RehearsalArchive {
    public static final int MAX_BYTES=200000;
    public final String route,checkpoints,stages;
    public RehearsalArchive(String route,String checkpoints,String stages) {
        if (route==null || checkpoints==null || stages==null || (checkpoints.isEmpty() && stages.isEmpty()))
            throw new IllegalArgumentException("没有可备份的演练资料");
        RouteArchive parsed=RouteArchive.decode(route);
        if (!parsed.encode().equals(route) || parsed.get(4).isEmpty()) throw new IllegalArgumentException("路线动作快照无效");
        strictUtf8(checkpoints); strictUtf8(stages);
        if (!checkpoints.isEmpty()) CheckpointPlan.load(route,route,checkpoints,parsed.get(4));
        if (!stages.isEmpty()) RouteStageDraft.validate(route,route,parsed.get(4),stages);
        this.route=route; this.checkpoints=checkpoints; this.stages=stages;
    }
    private static byte[] strictUtf8(String text) {
        try {
            ByteBuffer bytes=StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(text));
            byte[] result=new byte[bytes.remaining()]; bytes.get(result); return result;
        } catch (CharacterCodingException e) { throw new IllegalArgumentException("文字编码无效",e); }
    }
    private static String encodeText(String text) { return Base64.getEncoder().encodeToString(strictUtf8(text)); }
    private static String decodeText(String encoded) {
        try {
            byte[] bytes=Base64.getDecoder().decode(encoded);
            if (!Base64.getEncoder().encodeToString(bytes).equals(encoded)) throw new IllegalArgumentException("非规范编码");
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (IllegalArgumentException | CharacterCodingException e) { throw new IllegalArgumentException("备份编码无效",e); }
    }
    public String encode() {
        String data="REHEARSAL1\n"+encodeText(route)+"\n"+encodeText(checkpoints)+"\n"+encodeText(stages);
        if (data.length()>MAX_BYTES) throw new IllegalArgumentException("演练备份过大");
        return data;
    }
    public static RehearsalArchive decode(String data) {
        if (data==null || data.length()>MAX_BYTES) throw new IllegalArgumentException("备份缺失或过大");
        String[] parts=data.split("\\n",-1);
        if (parts.length!=4 || !parts[0].equals("REHEARSAL1")) throw new IllegalArgumentException("备份格式无效");
        RehearsalArchive archive=new RehearsalArchive(decodeText(parts[1]),decodeText(parts[2]),decodeText(parts[3]));
        if (!archive.encode().equals(data)) throw new IllegalArgumentException("备份非规范");
        return archive;
    }
}
