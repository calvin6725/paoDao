package com.paodao.safeprobe;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small validated local library; persistence is handled by the Activity, never runs actions. */
public final class ActionLibrary {
    public static final int MAX_PLANS = 20;
    private static final int MAX_SERIALIZED = 300000;
    private final LinkedHashMap<String, String> entries = new LinkedHashMap<>();
    private static String nameOf(String raw) {
        if (raw == null) throw new IllegalArgumentException("请输入方案名称");
        String name = raw.trim();
        if (name.isEmpty() || name.length() > 40) throw new IllegalArgumentException("名称长度须为1至40字符");
        for (int i=0; i<name.length(); i++) if (Character.isISOControl(name.charAt(i))) throw new IllegalArgumentException("名称不能包含控制字符");
        return name;
    }
    public void put(String rawName, String actions) {
        String name = nameOf(rawName);
        if (actions == null || actions.length() > 8000) throw new IllegalArgumentException("动作内容过长或为空");
        String error = ActionPlan.validate(actions);
        if (error != null) throw new IllegalArgumentException(error);
        if (!entries.containsKey(name) && entries.size() >= MAX_PLANS) throw new IllegalArgumentException("最多保存20个方案");
        entries.put(name, actions);
    }
    public String get(String rawName) { return entries.get(nameOf(rawName)); }
    public boolean remove(String rawName) { return entries.remove(nameOf(rawName)) != null; }
    public List<String> names() { return new ArrayList<>(entries.keySet()); }
    /** Merge into a new library, fail without mutation on a duplicate or overflow. */
    public ActionLibrary merged(ActionLibrary other) {
        if (other == null) throw new IllegalArgumentException("备份为空");
        ActionLibrary result = ActionLibrary.decode(encode());
        for (Map.Entry<String,String> e : other.entries.entrySet()) {
            if (result.entries.containsKey(e.getKey())) throw new IllegalArgumentException("存在同名方案，未导入");
            result.put(e.getKey(), e.getValue());
        }
        return result;
    }
    public String encode() {
        StringBuilder out = new StringBuilder("PLAN1");
        for (Map.Entry<String,String> e : entries.entrySet()) {
            out.append('\n').append(Base64.getEncoder().encodeToString(e.getKey().getBytes(StandardCharsets.UTF_8)))
                    .append(':').append(Base64.getEncoder().encodeToString(e.getValue().getBytes(StandardCharsets.UTF_8)));
        }
        if (out.length() > MAX_SERIALIZED) throw new IllegalArgumentException("数据过大");
        return out.toString();
    }
    private static String decodeText(String encoded) {
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (IllegalArgumentException | CharacterCodingException e) { throw new IllegalArgumentException("方案数据损坏", e); }
    }
    public static ActionLibrary decode(String encoded) {
        if (encoded == null || encoded.length() > MAX_SERIALIZED) throw new IllegalArgumentException("方案数据缺失或过大");
        String[] lines = encoded.split("\\n", -1);
        if (!lines[0].equals("PLAN1") || lines.length > MAX_PLANS + 1) throw new IllegalArgumentException("方案数据版本或数量错误");
        ActionLibrary result = new ActionLibrary();
        for (int i=1; i<lines.length; i++) {
            int colon=lines[i].indexOf(':');
            if (colon <= 0 || colon != lines[i].lastIndexOf(':')) throw new IllegalArgumentException("方案数据损坏");
            String name=decodeText(lines[i].substring(0,colon));
            if (!name.equals(nameOf(name)) || result.entries.containsKey(name)) throw new IllegalArgumentException("方案名称重复或不规范");
            result.put(name,decodeText(lines[i].substring(colon+1)));
        }
        return result;
    }
}
