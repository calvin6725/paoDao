package com.paodao.safeprobe;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;

/** Local snapshots for manual selection only; does not authorize or execute routes. */
public final class RouteLibrary {
    public static final int MAX_ROUTES=10;
    public static final int MAX_SERIALIZED=1_200_100;
    private final LinkedHashMap<String,String> entries=new LinkedHashMap<>();
    public List<String> names() { return new ArrayList<>(entries.keySet()); }
    public String get(String name) { return entries.get(name); }
    public void put(String archive,boolean replace) {
        RouteArchive route=RouteArchive.decode(archive);
        if (!route.encode().equals(archive)) throw new IllegalArgumentException("路线快照非规范");
        String name=route.get(0);
        if (entries.containsKey(name) && !replace) throw new IllegalArgumentException("已有同名路线");
        if (!entries.containsKey(name) && entries.size()>=MAX_ROUTES) throw new IllegalArgumentException("最多保存10条路线");
        entries.put(name,archive);
    }
    public boolean remove(String name) { return entries.remove(name)!=null; }
    /** Return a new library, rejecting duplicates and overflow without modifying either input. */
    public RouteLibrary merged(RouteLibrary incoming) {
        if (incoming==null) throw new IllegalArgumentException("路线库备份缺失");
        RouteLibrary result=decode(encode());
        for (String archive:incoming.entries.values()) result.put(archive,false);
        result.encode(); return result;
    }
    public String encode() {
        StringBuilder out=new StringBuilder("ROUTELIB1");
        for (String archive:entries.values())
            out.append('\n').append(Base64.getEncoder().encodeToString(archive.getBytes(StandardCharsets.US_ASCII)));
        if (out.length()>MAX_SERIALIZED) throw new IllegalArgumentException("路线库数据过大");
        return out.toString();
    }
    public static RouteLibrary decode(String encoded) {
        if (encoded==null || encoded.length()>MAX_SERIALIZED) throw new IllegalArgumentException("路线库过大或缺失");
        String[] lines=encoded.split("\\n",-1);
        if (!lines[0].equals("ROUTELIB1") || lines.length>MAX_ROUTES+1) throw new IllegalArgumentException("路线库格式或数量错误");
        RouteLibrary result=new RouteLibrary();
        for (int i=1;i<lines.length;i++) {
            try {
                byte[] bytes=Base64.getDecoder().decode(lines[i]);
                if (!Base64.getEncoder().encodeToString(bytes).equals(lines[i]) || bytes.length>RouteArchive.MAX_BYTES)
                    throw new IllegalArgumentException("路线编码无效");
                for (byte b:bytes) if ((b & 0x80)!=0) throw new IllegalArgumentException("路线编码无效");
                result.put(new String(bytes,StandardCharsets.US_ASCII),false);
            } catch (IllegalArgumentException e) { throw new IllegalArgumentException("路线库损坏",e); }
        }
        return result;
    }
}
