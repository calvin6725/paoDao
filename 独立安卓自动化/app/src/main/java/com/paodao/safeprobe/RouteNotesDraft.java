package com.paodao.safeprobe;

/** Formats unverified human notes; does not generate actions or infer missing data. */
public final class RouteNotesDraft {
    public static final class Result {
        public final String steps;
        public final int missing;
        private Result(String steps,int missing) { this.steps=steps; this.missing=missing; }
    }
    private RouteNotesDraft() { }
    public static Result prepare(String map,String spawn,String search,String fork,String exit) {
        String[] names={"地图","出生点","途经或搜索点","重要岔路或注意事项","撤离点"};
        String[] values={map,spawn,search,fork,exit};
        int missing=0;
        StringBuilder steps=new StringBuilder("【待人工确认的路线资料，不是动作】");
        for (int i=0;i<values.length;i++) {
            String value=validate(values[i]);
            if (value.isEmpty()) { missing++; value="（待补充）"; }
            steps.append('\n').append(names[i]).append('：').append(value);
        }
        return new Result(steps.toString(),missing);
    }
    private static String validate(String input) {
        if (input==null || input.length()>160) throw new IllegalArgumentException("每项资料最多160字符");
        String value=input;
        for (int i=0;i<value.length();i++) {
            char c=value.charAt(i);
            if (Character.isISOControl(c) || c=='\u2028' || c=='\u2029') throw new IllegalArgumentException("资料不可包含换行或控制字符");
            if (Character.isHighSurrogate(c)) {
                if (i+1>=value.length() || !Character.isLowSurrogate(value.charAt(++i))) throw new IllegalArgumentException("资料编码无效");
            } else if (Character.isLowSurrogate(c)) throw new IllegalArgumentException("资料编码无效");
        }
        return value.trim();
    }
}
