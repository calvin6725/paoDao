package com.paodao.safeprobe;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Validated transfer of one route draft and optional snapshots; no current profile or action library. */
public final class RouteArchive {
    public static final int MAX_BYTES=90000;
    private static final int[] LIMITS={80,160,8000,40,8000,256};
    private final String[] values;
    public RouteArchive(String[] values) {
        if (values == null || values.length != 6) throw new IllegalArgumentException("路线数据不完整");
        this.values=values.clone();
        for (int i=0;i<values.length;i++) {
            String v=values[i];
            if (v == null || v.length() > LIMITS[i]) throw new IllegalArgumentException("路线数据过长或缺失");
            for (int k=0;k<v.length();k++) {
                char c=v.charAt(k);
                if (Character.isHighSurrogate(c)) {
                    if (k+1 >= v.length() || !Character.isLowSurrogate(v.charAt(k+1))) throw new IllegalArgumentException("文本编码无效");
                    k++; continue;
                }
                if (Character.isLowSurrogate(c)) throw new IllegalArgumentException("文本编码无效");
                if (Character.isISOControl(c) && !((i==2 || i==4) && (c=='\n' || c=='\r' || c=='\t'))) throw new IllegalArgumentException("包含无效控制字符");
            }
        }
        for (int i=0;i<3;i++) if (values[i].trim().isEmpty() || !values[i].equals(values[i].trim())) throw new IllegalArgumentException("路线文字不完整或不规范");
        boolean bound=!values[3].isEmpty() || !values[4].isEmpty();
        if (bound) {
            ActionLibrary validator=new ActionLibrary(); validator.put(values[3],values[4]);
            if (!values[3].equals(values[3].trim())) throw new IllegalArgumentException("方案名称不规范");
        } else if (!values[5].isEmpty()) throw new IllegalArgumentException("配置快照没有动作绑定");
        if (!values[5].isEmpty() && !DeviceProfile.valid(values[5])) throw new IllegalArgumentException("设备快照无效");
    }
    public String get(int index) { return values[index]; }
    public String encode() {
        StringBuilder b=new StringBuilder("ROUTE1");
        for (String v:values) b.append('\n').append(Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8)));
        if (b.length() > MAX_BYTES) throw new IllegalArgumentException("路线备份过大");
        return b.toString();
    }
    public static RouteArchive decode(String data) {
        if (data == null || data.length() > MAX_BYTES) throw new IllegalArgumentException("路线备份过大或缺失");
        String[] parts=data.split("\\n",-1);
        if (parts.length != 7 || !parts[0].equals("ROUTE1")) throw new IllegalArgumentException("路线备份格式或版本错误");
        String[] values=new String[6];
        try {
            for (int i=0;i<6;i++) {
                byte[] b=Base64.getDecoder().decode(parts[i+1]);
                if (!Base64.getEncoder().encodeToString(b).equals(parts[i+1])) throw new IllegalArgumentException("非规范编码");
                values[i]=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
            }
        } catch (IllegalArgumentException | CharacterCodingException e) { throw new IllegalArgumentException("路线备份损坏",e); }
        return new RouteArchive(values);
    }
}
