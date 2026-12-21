package com.paodao.safeprobe;

/** One user-authored pair of scene labels per compiled action. Not scene recognition. */
public final class CheckpointPlan {
    public static final int MAX_TEXT=14000;
    private final String[] before,after;
    private CheckpointPlan(String[] before,String[] after) { this.before=before; this.after=after; }
    public static CheckpointPlan parse(String text,String actions) {
        if (text == null || text.length()>MAX_TEXT) throw new IllegalArgumentException("检查点文字缺失或过长");
        CompiledPlan plan=CompiledPlan.compile(actions);
        String[] lines=text.split("\\R",-1);
        if (lines.length != plan.size()) throw new IllegalArgumentException("检查点行数必须等于动作步数");
        String[] before=new String[lines.length],after=new String[lines.length];
        for (int i=0;i<lines.length;i++) {
            int arrow=lines[i].indexOf("->");
            if (arrow<0 || arrow!=lines[i].lastIndexOf("->")) throw new IllegalArgumentException("每行应为：前画面 -> 后画面");
            before[i]=label(lines[i].substring(0,arrow).trim()); after[i]=label(lines[i].substring(arrow+2).trim());
        }
        return new CheckpointPlan(before,after);
    }
    private static String label(String s) {
        if (s.isEmpty() || s.length()>64) throw new IllegalArgumentException("画面名称须为1至64字符");
        for (int i=0;i<s.length();i++) if (Character.isISOControl(s.charAt(i))) throw new IllegalArgumentException("画面名称不能包含控制字符");
        return s;
    }
    public int size() { return before.length; }
    public String before(int index) { return before[index]; }
    public String after(int index) { return after[index]; }
    /** Entire saved route archive must match, not just the action count. */
    public static CheckpointPlan load(String storedRoute,String currentRoute,String text,String actions) {
        if (storedRoute == null || storedRoute.isEmpty() || !storedRoute.equals(currentRoute))
            throw new IllegalArgumentException("路线已变化，请重新核对检查点");
        return parse(text,actions);
    }
}
