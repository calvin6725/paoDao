package com.paodao.safeprobe;

/** Converts manually entered video timestamps and observations into unverified notes, never actions. */
public final class RouteVideoNotes {
    private static final int MAX_INPUT=3000,MAX_EVENTS=12,MAX_NOTE=160;
    public static final class Result {
        public final String steps; public final int events;
        private Result(String steps,int events) { this.steps=steps; this.events=events; }
    }
    private RouteVideoNotes() { }
    /** Each nonblank line: MM:SS followed by a space and a human observation, in strict time order. */
    public static Result prepare(String input) {
        if (input==null || input.length()>MAX_INPUT) throw new IllegalArgumentException("视频标注最多3000字符");
        String normalized=input.replace("\r\n","\n");
        String[] lines=normalized.split("\n",-1); int count=0,previous=-1;
        StringBuilder result=new StringBuilder("【人工视频标注，时间仅供回看；不是动作或已验证路线】");
        for (int i=0;i<lines.length;i++) {
            String line=lines[i].trim(); if (line.isEmpty()) continue;
            if (++count>MAX_EVENTS) throw new IllegalArgumentException("最多12条视频标注");
            if (line.length()<7 || line.charAt(2)!=':' || line.charAt(5)!=' ' ||
                    !digit(line.charAt(0)) || !digit(line.charAt(1)) || !digit(line.charAt(3)) || !digit(line.charAt(4)))
                throw new IllegalArgumentException("第"+(i+1)+"行格式应为 MM:SS 空格 描述");
            int minutes=(line.charAt(0)-'0')*10+line.charAt(1)-'0';
            int seconds=(line.charAt(3)-'0')*10+line.charAt(4)-'0';
            if (minutes>59 || seconds>59) throw new IllegalArgumentException("第"+(i+1)+"行时间超出00:00至59:59");
            int time=minutes*60+seconds;
            if (time<=previous) throw new IllegalArgumentException("第"+(i+1)+"行时间必须晚于上一条");
            String note=line.substring(6).trim();
            if (note.isEmpty() || note.length()>MAX_NOTE) throw new IllegalArgumentException("第"+(i+1)+"行描述须为1至160字符");
            for (int j=0;j<note.length();j++) {
                char c=note.charAt(j);
                if (Character.isISOControl(c) || c=='\u2028' || c=='\u2029') throw new IllegalArgumentException("描述不能包含控制字符");
                if (Character.isHighSurrogate(c)) {
                    if (j+1>=note.length() || !Character.isLowSurrogate(note.charAt(++j))) throw new IllegalArgumentException("描述编码无效");
                } else if (Character.isLowSurrogate(c)) throw new IllegalArgumentException("描述编码无效");
            }
            previous=time;
            result.append('\n').append(line,0,5).append(" — ").append(note);
        }
        if (count<2) throw new IllegalArgumentException("至少填写两条不同时间的人工观察");
        return new Result(result.toString(),count);
    }
    private static boolean digit(char c) { return c>='0' && c<='9'; }
}
